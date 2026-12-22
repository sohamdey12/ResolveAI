package com.resolveai.ai;

import static com.resolveai.ai.SafeText.*;
import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import com.resolveai.tickets.Ticket;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class TicketAdvice {
  private final Gemini model;
  private final JdbcTemplate db;
  private final Retrieval retrieval;

  TicketAdvice(Gemini model, JdbcTemplate db, Retrieval retrieval) {
    this.model = model;
    this.db = db;
    this.retrieval = retrieval;
  }

  enum Team {
    WORKPLACE,
    APPLICATIONS,
    NETWORK,
    IDENTITY,
    SERVICE_DESK
  }

  record Classification(
      Ticket.Category category, Ticket.Priority priority, Team team, String summary) {}

  record Suggestion(String summary, String resolution) {}

  record Context(String title, String description, String status, long version) {}

  record Advice(String summary, String resolution, List<Retrieval.Hit> similar) {}

  Classification classify(String title, String description) {
    var data = Map.of("subject", review(title), "description", review(description));
    var raw =
        model.json(
            """
            Classify the incident. Return only JSON with exactly four string fields.
            category: HARDWARE, SOFTWARE, NETWORK, ACCESS, or OTHER.
            priority: LOW, MEDIUM, HIGH, or CRITICAL. Reserve CRITICAL for widespread outages.
            team: WORKPLACE, APPLICATIONS, NETWORK, IDENTITY, or SERVICE_DESK.
            summary: one factual sentence under 300 characters.
            """,
            json(data));
    var c = parse(raw, Classification.class);
    if (c.category == null || c.priority == null || c.team == null) throw Gemini.invalid();
    var fields = SafeText.JSON.readTree(raw);
    if (!fields.path("category").isString()
        || !fields.path("team").isString()
        || !fields.path("priority").isString()
        || !fields.path("summary").isString()
        || !fields.path("category").asString().equals(c.category.name())
        || !fields.path("team").asString().equals(c.team.name())
        || !fields.path("priority").asString().equals(c.priority.name())) throw Gemini.invalid();
    return new Classification(c.category, c.priority, c.team, output(c.summary, 300));
  }

  Advice advise(Account actor, long id, long version) {
    var context =
        db
            .query(
                """
                select title,description,status,version from tickets where id=? and (owner_id=? or ?)
                """,
                (r, i) -> new Context(r.getString(1), r.getString(2), r.getString(3), r.getLong(4)),
                id,
                actor.id,
                actor.staff())
            .stream()
            .findFirst()
            .orElseThrow(() -> missing());
    check(context.version, version);
    review(context.title);
    review(context.description);
    var events =
        db.query(
            """
            select kind, left(body,800) from ticket_events where ticket_id=?
            and kind in ('COMMENT','REOPENED','RESOLVED') order by id desc limit 6
            """,
            (r, i) -> Map.of("kind", r.getString(1), "text", review(r.getString(2))),
            id);
    var similar =
        actor.staff()
            ? retrieval.search(actor, context.title + " " + context.description, id)
            : List.<Retrieval.Hit>of();
    var data =
        Map.of(
            "ticket",
            context,
            "newestFirst",
            events,
            "relatedFixes",
            similar.stream().limit(3).map(Retrieval.Hit::passage).toList());
    var response =
        parse(
            model.json(
                """
                Return only JSON with two strings: summary (under 650 characters) and resolution (under 1200).
                Summarize only reported facts and work done on this ticket. Suggest safe, reversible
                troubleshooting steps to review. Distinguish proposed steps from completed work.
                Do not suggest code, scripts, links, disabling security controls or bulk changes.
                """,
                json(data)),
            Suggestion.class);
    return new Advice(output(response.summary, 650), output(response.resolution, 1200), similar);
  }
}
