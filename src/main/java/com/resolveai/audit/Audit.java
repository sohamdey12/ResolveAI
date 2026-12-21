package com.resolveai.audit;

import static com.resolveai.common.Api.bad;

import com.resolveai.accounts.Account;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class Audit {
  private final JdbcTemplate db;

  public Audit(JdbcTemplate db) {
    this.db = db;
  }

  public void record(Account actor, String action, String target) {
    db.update(
        "insert into audit(actor_id,action,target) values(?,?,?)",
        actor == null ? null : actor.id,
        action,
        target);
  }

  record Entry(long id, String actor, String action, String target, Instant createdAt) {}

  @GetMapping("/api/audit")
  List<Entry> history(@RequestParam(defaultValue = "0") int page) {
    if (page < 0) throw bad("Invalid page.");
    return db.query(
        """
        select h.*,coalesce(a.name,'System') actor from audit h left join accounts a on a.id=h.actor_id
        order by h.id desc limit 30 offset ?
        """,
        (r, i) ->
            new Entry(
                r.getLong("id"),
                r.getString("actor"),
                r.getString("action"),
                r.getString("target"),
                r.getTimestamp("created_at").toInstant()),
        page * 30L);
  }
}
