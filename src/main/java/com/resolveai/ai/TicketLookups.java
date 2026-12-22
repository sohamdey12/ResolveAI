package com.resolveai.ai;

import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import java.time.Instant;
import java.util.*;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class TicketLookups {
  private final JdbcTemplate db;
  private final Gemini model;

  TicketLookups(JdbcTemplate db, Gemini model) {
    this.db = db;
    this.model = model;
  }

  record Fact(long id, String status, Instant dueAt, boolean overdue) {}

  record Result(String lookup, List<Fact> tickets) {}

  // Only one call is dispatched locally. No ticket data is returned to the model.
  Result answer(Account actor, String question) {
    var tools = new Reads(actor, db);
    var call = model.select(SafeText.review(question), ToolCallbacks.from(tools));
    var args = SafeText.parse(call.arguments(), tools.jackson.databind.JsonNode.class);
    if (!args.isObject()) throw Gemini.invalid();
    if (call.name().equals("listMyTickets") && args.isEmpty())
      return new Result(call.name(), tools.listMyTickets());
    if (args.size() != 1
        || !args.has("ticketId")
        || !args.get("ticketId").isIntegralNumber()
        || !args.get("ticketId").canConvertToLong()) throw Gemini.invalid();
    long id = args.get("ticketId").asLong();
    if (id <= 0 || !question.matches("(?s).*(?<![0-9])" + id + "(?![0-9]).*"))
      throw bad("Include the ticket number in your question.");
    Fact row =
        switch (call.name()) {
          case "ticketStatus" -> tools.ticketStatus(id);
          case "ticketSla" -> tools.ticketSla(id);
          default -> throw Gemini.invalid();
        };
    return new Result(call.name(), List.of(row));
  }

  static class Reads {
    private final Account actor;
    private final JdbcTemplate db;

    Reads(Account actor, JdbcTemplate db) {
      this.actor = actor;
      this.db = db;
    }

    @Tool(description = "Show my ten most recently updated personal tickets.")
    public List<Fact> listMyTickets() {
      return rows(null);
    }

    @Tool(description = "Read a specific ticket's lifecycle status by ticketId.")
    public Fact ticketStatus(long ticketId) {
      return one(ticketId);
    }

    @Tool(description = "Read the SLA deadline and overdue state for ticketId.")
    public Fact ticketSla(long ticketId) {
      return one(ticketId);
    }

    private Fact one(long id) {
      return rows(id).stream().findFirst().orElseThrow(() -> missing());
    }

    private List<Fact> rows(Long id) {
      return db.query(
          """
          select id,status,due_at,(resolved_at is null and due_at<now()) from tickets
          where (owner_id=? or ?) and id=coalesce(?,id)
          order by updated_at desc,id desc limit 10
          """,
          (r, i) ->
              new Fact(
                  r.getLong(1), r.getString(2), r.getTimestamp(3).toInstant(), r.getBoolean(4)),
          actor.id,
          id != null && actor.staff(),
          id);
    }
  }
}
