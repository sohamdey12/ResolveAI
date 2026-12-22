package com.resolveai.tickets;

import static com.resolveai.common.Api.*;
import static com.resolveai.tickets.Ticket.*;

import com.resolveai.accounts.Account;
import com.resolveai.audit.Audit;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

interface Tickets extends JpaRepository<Ticket, Long> {
  @EntityGraph(attributePaths = {"owner", "assignee"})
  @Query(
      """
      select t from Ticket t where (:staff=true or t.owner.id=:actorId)
      and (:status is null or t.status=:status) and (:priority is null or t.priority=:priority)
      and (:category is null or t.category=:category)
      and (:mine=false or t.assignee.id=:actorId)
      and (:late=false or (t.resolvedAt is null and t.dueAt<:now))
      and (locate(lower(:q),lower(t.title))>0 or str(t.id)=:q)
      order by t.updatedAt desc,t.id desc
      """)
  Page<Ticket> search(
      boolean staff,
      long actorId,
      Status status,
      Priority priority,
      Category category,
      boolean mine,
      boolean late,
      Instant now,
      String q,
      Pageable page);
}

@RestController
@RequestMapping("/api/tickets")
@Transactional
class Desk {
  private final Tickets tickets;
  private final Policies policies;
  private final Audit audit;
  private final JdbcTemplate db;
  private final EntityManager em;

  Desk(Tickets tickets, Policies policies, Audit audit, JdbcTemplate db, EntityManager em) {
    this.tickets = tickets;
    this.policies = policies;
    this.audit = audit;
    this.db = db;
    this.em = em;
  }

  record Results(List<View> items, long total) {}

  record Event(long id, String kind, String body, String actor, Instant createdAt) {}

  record Detail(View ticket, List<Event> events) {}

  record Create(
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 8000) String description,
      @NotNull Category category,
      @NotNull Priority priority) {}

  record Route(
      @NotNull Category category,
      @NotNull Priority priority,
      Long assigneeId,
      @NotNull Long version) {}

  record Transition(@NotNull Status status, @Size(max = 4000) String note, @NotNull Long version) {}

  record Comment(@NotBlank @Size(max = 4000) String body) {}

  @GetMapping
  Results search(
      @RequestAttribute Account actor,
      @RequestParam(required = false) Status status,
      @RequestParam(required = false) Priority priority,
      @RequestParam(required = false) Category category,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "false") boolean late,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int page) {
    if (page < 0 || page > 1000000 || q.length() > 180) throw bad("Invalid search.");
    var results =
        tickets.search(
            actor.staff(),
            actor.id,
            status,
            priority,
            category,
            mine,
            late,
            Instant.now(),
            q.strip().replaceFirst("^#", ""),
            PageRequest.of(page, 10));
    return new Results(results.map(Ticket::view).getContent(), results.getTotalElements());
  }

  private Ticket get(Account actor, long id) {
    var ticket = tickets.findById(id).orElseThrow(() -> missing());
    if (!actor.staff() && !ticket.owns(actor)) throw missing();
    return ticket;
  }

  @GetMapping("/{id}")
  Detail detail(@RequestAttribute Account actor, @PathVariable long id) {
    var ticket = get(actor, id);
    return new Detail(
        ticket.view(),
        db.query(
            """
            select e.*,coalesce(a.name,'System') actor from ticket_events e left join accounts a on a.id=e.actor_id
            where ticket_id=? order by e.id desc
            """,
            (r, i) ->
                new Event(
                    r.getLong("id"),
                    r.getString("kind"),
                    r.getString("body"),
                    r.getString("actor"),
                    r.getTimestamp("created_at").toInstant()),
            id));
  }

  private View event(Ticket t, Account actor, String kind, String body) {
    tickets.saveAndFlush(t);
    db.update(
        "insert into ticket_events(ticket_id,actor_id,kind,body) values(?,?,?,?)",
        t.id,
        actor.id,
        kind,
        body);
    audit.record(actor, kind, "Ticket #" + t.id);
    return t.view();
  }

  @PostMapping
  View create(@RequestAttribute Account actor, @Valid @RequestBody Create data) {
    Ticket t = new Ticket();
    t.title = data.title.strip();
    t.description = data.description.strip();
    t.owner = actor;
    t.category = data.category;
    t.priority = data.priority;
    t.createdAt = t.updatedAt = Instant.now();
    t.dueAt = policies.deadline(t.createdAt, t.priority);
    return event(t, actor, "OPENED", "Ticket created");
  }

  @PutMapping("/{id}")
  View route(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Route data) {
    actor.requireStaff();
    var t = get(actor, id);
    check(t.version, data.version);
    if (t.status == Status.CLOSED) throw bad("This ticket is closed.");
    Account assignee = null;
    if (data.assigneeId != null) {
      assignee = em.find(Account.class, data.assigneeId, LockModeType.PESSIMISTIC_READ);
      if (assignee == null || !assignee.active || !assignee.staff())
        throw bad("Select an active engineer.");
    } else if (t.status != Status.OPEN) throw bad("An assignee is required.");
    if (t.status == Status.RESOLVED && (t.priority != data.priority || t.category != data.category))
      throw bad("Resolved tickets can only be reassigned.");
    t.assignee = assignee;
    t.category = data.category;
    if (t.priority != data.priority) {
      t.priority = data.priority;
      t.dueAt = policies.deadline(t.createdAt, t.priority);
    }
    t.updatedAt = Instant.now();
    return event(
        t,
        actor,
        "UPDATED",
        (assignee == null ? "Unassigned" : assignee.name)
            + " · "
            + t.category
            + " · "
            + t.priority);
  }

  @PostMapping("/{id}/status")
  View transition(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Transition data) {
    var t = get(actor, id);
    check(t.version, data.version);
    boolean reopen = t.status == Status.RESOLVED && data.status == Status.IN_PROGRESS;
    t.transition(actor, data.status, data.note, Instant.now());
    return event(
        t,
        actor,
        reopen ? "REOPENED" : data.status.name(),
        data.note == null ? "" : data.note.strip());
  }

  @PostMapping("/{id}/comments")
  View comment(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Comment data) {
    var t = get(actor, id);
    if (t.status == Status.CLOSED) throw bad("This ticket is closed.");
    t.updatedAt = Instant.now();
    return event(t, actor, "COMMENT", data.body.strip());
  }
}
