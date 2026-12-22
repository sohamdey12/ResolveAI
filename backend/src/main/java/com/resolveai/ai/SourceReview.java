package com.resolveai.ai;

import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import com.resolveai.audit.Audit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/sources")
@Transactional
class SourceReview {
  private final JdbcTemplate db;
  private final Gemini model;
  private final Audit audit;

  SourceReview(JdbcTemplate db, Gemini model, Audit audit) {
    this.db = db;
    this.model = model;
    this.audit = audit;
  }

  enum Kind {
    ARTICLE,
    RESOLUTION
  }

  record Approval(
      @NotNull Kind kind,
      @Positive long id,
      @NotNull Long version,
      @Size(max = 3000) String summary,
      @AssertTrue boolean demo) {}

  record Source(
      long sourceId,
      Long articleId,
      Long ticketId,
      String text,
      int total,
      int ready,
      int failed) {}

  @GetMapping
  List<Source> list(@RequestAttribute Account actor) {
    actor.requireStaff();
    return db.query(
        """
        select s.id,s.article_id,s.ticket_id,
          case when s.ticket_id is not null then string_agg(c.passage,' ' order by c.position) end as body,
          count(*),count(*) filter(where c.state='READY'),count(*) filter(where c.state='FAILED')
        from ai_sources s join ai_chunks c on c.source_id=s.id group by s.id order by s.id
        """,
        (r, i) ->
            new Source(
                r.getLong(1),
                r.getObject(2, Long.class),
                r.getObject(3, Long.class),
                r.getString(4),
                r.getInt(5),
                r.getInt(6),
                r.getInt(7)));
  }

  record Material(String title, String body, long version) {}

  @PostMapping
  void approve(@RequestAttribute Account actor, @Valid @RequestBody Approval a) {
    actor.requireStaff();
    boolean article = a.kind == Kind.ARTICLE;
    if (!article) actor.requireAdmin();
    model.requireAvailable();
    Material source =
        db
            .query(
                article
                    ? "select title,body,version from articles where id=? and state='PUBLISHED' for"
                          + " update"
                    : "select category,null,version from tickets where id=? and status in"
                          + " ('RESOLVED','CLOSED') for update",
                (r, i) -> new Material(r.getString(1), r.getString(2), r.getLong(3)),
                a.id)
            .stream()
            .findFirst()
            .orElseThrow(() -> missing());
    check(source.version, a.version);
    String title = article ? SafeText.review(source.title) : source.title + " incident";
    String body = SafeText.review(article ? source.body : a.summary);
    if (!article && body.length() < 20) throw bad("Include both the issue and its verified fix.");
    long key =
        db.queryForObject(
            """
            insert into ai_sources(article_id,ticket_id,reviewed_by,title,model)
            values(?,?,?,?,?) returning id
            """,
            Long.class,
            article ? a.id : null,
            article ? null : a.id,
            actor.id,
            title,
            Gemini.EMBED);
    var passages = split(body);
    for (int i = 0; i < passages.size(); i++) {
      db.update(
          "insert into ai_chunks(source_id,position,passage) values(?,?,?)",
          key,
          i,
          passages.get(i));
    }
    audit.record(actor, "Approved for AI search", a.kind + " #" + a.id);
  }

  @PostMapping("/{id}/retry")
  void retry(@RequestAttribute Account actor, @PathVariable long id) {
    actor.requireStaff();
    model.requireAvailable();
    if (db.update(
            """
            update ai_chunks set state='PENDING' where source_id=? and state='FAILED'
            and exists(select 1 from ai_sources where id=? and (article_id is not null or ?))
            """,
            id,
            id,
            actor.role == Account.Role.ADMIN)
        == 0) throw missing();
    audit.record(actor, "Retried embeddings", "Source #" + id);
  }

  @DeleteMapping("/{id}")
  void withdraw(@RequestAttribute Account actor, @PathVariable long id) {
    actor.requireStaff();
    if (db.update(
            "delete from ai_sources where id=? and (article_id is not null or ?)",
            id,
            actor.role == Account.Role.ADMIN)
        == 0) throw missing();
    audit.record(actor, "Withdrew AI approval", "Source #" + id);
  }

  // Split on word boundaries and retain a small amount of context across chunks.
  static List<String> split(String text) {
    List<String> result = new ArrayList<>();
    for (int start = 0; start < text.length(); ) {
      int end = Math.min(start + 1600, text.length());
      if (end < text.length()) {
        int boundary = Math.max(text.lastIndexOf(' ', end), text.lastIndexOf('\n', end));
        if (boundary > start + 1000) end = boundary;
        if (Character.isLowSurrogate(text.charAt(end))) end--;
      }
      String part = text.substring(start, end).strip();
      if (!part.isEmpty()) result.add(part);
      if (end == text.length()) break;
      start = end - 160;
      if (Character.isLowSurrogate(text.charAt(start))) start++;
    }
    return result;
  }
}
