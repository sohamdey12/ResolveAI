package com.resolveai.ai;

import com.resolveai.accounts.Account;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Conversations {
  static final int LIMIT = 6;
  private final JdbcTemplate db;

  Conversations(JdbcTemplate db) {
    this.db = db;
  }

  record Citation(long chunkId, Long articleId, Long ticketId, String title, String quote) {}

  record Turn(String question, String answer, List<Citation> citations) {}

  List<Turn> recent(Account actor) {
    return db.query(
        """
        select answer from (
          select id,answer from ai_turns m where user_id=? and created_at>now()-interval '24 hours'
          and cardinality(chunk_ids)=(select count(*) from searchable_chunks c
            where c.id=any(m.chunk_ids) and (c.ticket_id is null or ?) and c.model=?)
          order by id desc limit ?
        ) last_turns order by id
        """,
        (r, i) -> SafeText.parse(r.getString(1), Turn.class),
        actor.id,
        actor.staff(),
        Gemini.EMBED,
        LIMIT);
  }

  @Transactional
  public void remember(Account actor, Turn turn) {
    // Lock the cited rows so concurrent archive/reopen cannot leave a stale conversation.
    var ids = turn.citations.stream().map(Citation::chunkId).distinct().sorted().toList();
    for (long id : ids) {
      if (db.queryForList(
              """
              select id from ai_chunks where id=? and state='READY' for share
              """,
              Long.class,
              id)
          .isEmpty()) throw Gemini.invalid();
    }
    db.queryForObject("select id from accounts where id=? for update", Long.class, actor.id);
    String array = "{" + String.join(",", ids.stream().map(String::valueOf).toList()) + "}";
    db.update(
        "insert into ai_turns(user_id,question,answer,chunk_ids) values(?,?,?,?::bigint[])",
        actor.id,
        turn.question,
        SafeText.json(turn),
        array);
    db.update(
        """
        delete from ai_turns where user_id=? and id in
        (select id from ai_turns where user_id=? order by id desc offset ?)
        """,
        actor.id,
        actor.id,
        LIMIT);
  }

  void clear(Account actor) {
    db.update("delete from ai_turns where user_id=?", actor.id);
  }
}
