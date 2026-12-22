package com.resolveai.ai;

import com.resolveai.accounts.Account;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class Retrieval {
  private final JdbcTemplate db;
  private final Gemini model;

  Retrieval(JdbcTemplate db, Gemini model) {
    this.db = db;
    this.model = model;
  }

  record Job(long id, String title, String passage) {}

  record Hit(
      long chunkId,
      Long articleId,
      Long ticketId,
      String title,
      String passage,
      double similarity) {
    static Hit read(ResultSet r, int row) throws SQLException {
      return new Hit(
          r.getLong("id"),
          r.getObject("article_id", Long.class),
          r.getObject("ticket_id", Long.class),
          r.getString("title"),
          r.getString("passage"),
          r.getDouble("score"));
    }
  }

  // One durable job per tick. Network calls never hold a database connection or block ticket
  // writes.
  @Scheduled(
      fixedDelayString = "${resolve.index-delay:4000}",
      initialDelayString = "${resolve.index-delay:4000}")
  void indexNext() {
    if (!model.available() || model.coolingDown()) return;
    var next =
        db.query(
            """
            select c.id,s.title,c.passage from ai_chunks c join ai_sources s on s.id=c.source_id
            where c.state='PENDING' and s.model=? and not exists
              (select 1 from ai_chunks f where f.source_id=c.source_id and f.state='FAILED')
            order by c.id limit 1
            """,
            (r, i) -> new Job(r.getLong(1), r.getString(2), r.getString(3)),
            Gemini.EMBED);
    if (next.isEmpty()) return;
    var job = next.getFirst();
    try {
      float[] vector = model.embed("title: " + job.title + " | text: " + job.passage);
      db.update(
          "update ai_chunks set embedding=?::vector,state='READY' where id=? and state='PENDING'",
          Arrays.toString(vector),
          job.id);
    } catch (ResponseStatusException ex) {
      db.update("update ai_chunks set state='FAILED' where id=? and state='PENDING'", job.id);
    }
  }

  List<Hit> search(Account actor, String query, Long excludeTicket) {
    boolean incidents = excludeTicket != null;
    if (incidents) actor.requireStaff();
    model.requireAvailable();
    String scope =
        " from searchable_chunks where model=? and (ticket_id is null or ?) and (?=false or"
            + " ticket_id<>?)";
    Object[] parameters = {Gemini.EMBED, actor.staff(), incidents, incidents ? excludeTicket : 0L};
    if (!Boolean.TRUE.equals(
        db.queryForObject("select exists(select 1" + scope + ")", Boolean.class, parameters)))
      return List.of();
    String vector =
        Arrays.toString(model.embed("task: search result | query: " + SafeText.review(query)));
    return db.query(
        """
        select * from (
          select id,article_id,ticket_id,title,passage,1-(embedding <=> ?::vector) score
        """
            + scope
            + """
            ) matches where score>=0.50 order by score desc,id limit 6
            """,
        Hit::read,
        vector,
        parameters[0],
        parameters[1],
        parameters[2],
        parameters[3]);
  }
}
