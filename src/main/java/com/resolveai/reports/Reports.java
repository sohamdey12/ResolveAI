package com.resolveai.reports;

import com.resolveai.accounts.Account;
import java.util.List;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
class Reports {
  private final JdbcTemplate db;

  Reports(JdbcTemplate db) {
    this.db = db;
  }

  record Counts(long open, long progress, long resolved, long closed, long overdue, long met) {}

  record Day(String date, long created, long resolved) {}

  record Summary(Counts counts, List<Day> trend) {}

  record Load(String name, long active, long overdue, long resolved) {}

  record Breakdown(String label, long total, long overdue, long completed, long met) {}

  record Analytics(List<Load> workload, List<Breakdown> priorities, List<Breakdown> categories) {}

  @GetMapping("/api/dashboard")
  Summary dashboard(@RequestAttribute Account actor) {
    Long scope = actor.staff() ? null : actor.id;
    var counts =
        db.queryForObject(
            """
            select count(*) filter(where status='OPEN'),count(*) filter(where status='IN_PROGRESS'),
            count(*) filter(where status='RESOLVED'),count(*) filter(where status='CLOSED'),
            count(*) filter(where resolved_at is null and due_at<now()),count(*) filter(where resolved_at<=due_at)
            from tickets where owner_id=coalesce(?,owner_id)
            """,
            (r, i) ->
                new Counts(
                    r.getLong(1),
                    r.getLong(2),
                    r.getLong(3),
                    r.getLong(4),
                    r.getLong(5),
                    r.getLong(6)),
            scope);
    var trend =
        db.query(
            """
            with days as (select (now() at time zone 'UTC')::date - n as day from generate_series(0,13) n),
            filtered as (select created_at,resolved_at from tickets where owner_id=coalesce(?,owner_id)
                and greatest(created_at,resolved_at) >= now()-interval '14 days')
            select day,count(*) filter(where (created_at at time zone 'UTC')::date=day),
                count(*) filter(where (resolved_at at time zone 'UTC')::date=day)
            from days left join filtered on true group by day order by day
            """,
            (r, i) -> new Day(r.getString(1), r.getLong(2), r.getLong(3)),
            scope);
    return new Summary(counts, trend);
  }

  @GetMapping("/api/reports")
  Analytics reports() {
    var workload =
        db.query(
            """
            select coalesce(a.name,'Unassigned'),count(*) filter(where t.resolved_at is null),
            count(*) filter(where t.resolved_at is null and t.due_at<now()),count(t.resolved_at)
            from tickets t left join accounts a on t.assignee_id=a.id group by a.id order by 2 desc,1
            """,
            (r, i) -> new Load(r.getString(1), r.getLong(2), r.getLong(3), r.getLong(4)));
    return new Analytics(workload, breakdown("priority"), breakdown("category"));
  }

  private List<Breakdown> breakdown(String field) {
    return db.query(
        """
        select %s,count(*),count(*) filter(where resolved_at is null and due_at<now()),
        count(resolved_at),count(*) filter(where resolved_at<=due_at) from tickets group by 1 order by 2 desc
        """
            .formatted(field),
        (r, i) ->
            new Breakdown(r.getString(1), r.getLong(2), r.getLong(3), r.getLong(4), r.getLong(5)));
  }

  static String cell(String value) {
    if (value == null) return "\"\"";
    if (value.stripLeading().matches("(?s)^[=+@-].*")) value = "'" + value;
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }

  @GetMapping(value = "/api/reports/export", produces = "text/csv")
  ResponseEntity<String> csv() {
    StringBuilder out =
        new StringBuilder(
            "ID,Title,Status,Priority,Category,Requester,Assigned"
                + " to,Created,Due,Resolved,Overdue\r\n");
    db.query(
        """
        select t.id,t.title,t.status,t.priority,t.category,a.name,b.name,t.created_at,t.due_at,t.resolved_at,
        t.resolved_at is null and t.due_at<now() from tickets t join accounts a on t.owner_id=a.id
        left join accounts b on t.assignee_id=b.id order by t.id
        """,
        r -> {
          for (int i = 1; i <= 11; i++) {
            if (i > 1) out.append(',');
            out.append(cell(r.getString(i)));
          }
          out.append("\r\n");
        });
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=resolveai-tickets.csv")
        .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
        .body(out.toString());
  }
}
