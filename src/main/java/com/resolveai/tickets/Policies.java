package com.resolveai.tickets;

import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import com.resolveai.audit.Audit;
import com.resolveai.tickets.Ticket.Priority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Transactional
class Policies {
  private final JdbcTemplate db;
  private final Audit audit;

  Policies(JdbcTemplate db, Audit audit) {
    this.db = db;
    this.audit = audit;
  }

  record Policy(Priority priority, int hours, long version) {}

  record Edit(@Min(1) @Max(8760) int hours, @NotNull Long version) {}

  @GetMapping("/api/policies")
  List<Policy> list() {
    return db.query(
        "select * from policies order by hours",
        (r, i) ->
            new Policy(
                Priority.valueOf(r.getString("priority")),
                r.getInt("hours"),
                r.getLong("version")));
  }

  @PutMapping("/api/policies/{priority}")
  void edit(
      @RequestAttribute Account actor,
      @PathVariable Priority priority,
      @Valid @RequestBody Edit edit) {
    actor.requireAdmin();
    check(
        db.update(
            "update policies set hours=?,version=version+1 where priority=? and version=?",
            edit.hours,
            priority.name(),
            edit.version),
        1);
    audit.record(actor, "Set target to " + edit.hours + "h", "SLA " + priority);
  }

  Instant deadline(Instant opened, Priority priority) {
    return opened.plus(
        db.queryForObject(
            "select hours from policies where priority=?", Integer.class, priority.name()),
        ChronoUnit.HOURS);
  }

  @Scheduled(fixedDelayString = "${resolve.escalation-delay:60000}")
  public void escalate() {
    db.update(
        """
        with inserted as (
          insert into ticket_events(ticket_id,kind,body)
          select id,'ESCALATED','Resolution deadline passed' from tickets t
          where resolved_at is null and due_at<now()
            and not exists(select 1 from ticket_events e where e.ticket_id=t.id and kind='ESCALATED')
          on conflict do nothing returning ticket_id
        )
        insert into audit(action,target) select 'Escalated','Ticket #'||ticket_id from inserted
        """);
  }
}
