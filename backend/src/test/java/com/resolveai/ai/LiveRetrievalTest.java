package com.resolveai.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.resolveai.accounts.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RESOLVE_LIVE", matches = "true")
@EnabledIfEnvironmentVariable(named = "RESOLVE_INTEGRATION", matches = "true")
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:postgresql://localhost:55438/resolveai_test",
      "spring.datasource.username=resolveai",
      "spring.datasource.password=${POSTGRES_PASSWORD}",
      "resolve.admin-email=admin@test.example",
      "resolve.admin-password=${POSTGRES_PASSWORD}",
      "resolve.demo-password=${POSTGRES_PASSWORD}",
      "resolve.index-delay=3600000",
      "resolve.ai-enabled=true"
    })
@Transactional
class LiveRetrievalTest {
  @Autowired Accounts accounts;
  @Autowired JdbcTemplate db;
  @Autowired SourceReview review;
  @Autowired Retrieval retrieval;
  @Autowired Troubleshooting assistant;
  @Autowired TicketAdvice advice;
  @Autowired Conversations memory;

  @Test
  void liveSyntheticWorkflow() {
    assertEquals(0, db.queryForObject("select count(*) from ai_sources", Integer.class));
    Account admin = accounts.findByEmail("admin@test.example").orElseThrow();
    Account employee = accounts.findByEmail("employee@resolve.example").orElseThrow();
    memory.clear(employee);
    long article =
        db.queryForObject(
            """
            insert into articles(title,body,category,state,author_id,updated_at)
            values ('Reconnect to Northstar VPN','Disconnect the current session. Select the Northstar Blue gateway. Approve the sign-in on the registered device.','NETWORK','PUBLISHED',?,now()) returning id
            """,
            Long.class,
            admin.id);
    review.approve(
        admin, new SourceReview.Approval(SourceReview.Kind.ARTICLE, article, 0L, null, true));
    retrieval.indexNext();
    assertEquals(1, review.list(admin).getFirst().ready());
    long unrelated =
        db.queryForObject(
            """
            insert into articles(title,body,category,state,author_id,updated_at)
            values ('Printer setup','Load the label roll and calibrate the paper sensor.','HARDWARE','PUBLISHED',?,now()) returning id
            """,
            Long.class,
            admin.id);
    review.approve(
        admin, new SourceReview.Approval(SourceReview.Kind.ARTICLE, unrelated, 0L, null, true));
    retrieval.indexNext();
    assertEquals(
        unrelated,
        retrieval
            .search(employee, "How do I load labels into a printer?", null)
            .getFirst()
            .articleId());
    assertEquals(
        article,
        retrieval.search(employee, "Reconnect to Northstar VPN", null).getFirst().articleId());
    var turn =
        assistant.ask(employee, "Which VPN gateway should I select to reconnect at Northstar?");
    assertFalse(turn.citations().isEmpty());
    assertTrue(turn.answer().contains("Northstar Blue"));
    assertEquals(article, turn.citations().getFirst().articleId());
    assertEquals(1, memory.recent(employee).size());
    long resolved = ticket(admin, true), open = ticket(admin, false);
    review.approve(
        admin,
        new SourceReview.Approval(
            SourceReview.Kind.RESOLUTION,
            resolved,
            0L,
            "Northstar VPN connection failed. Restored the VPN by selecting the Northstar Blue"
                + " gateway and approving the sign-in.",
            true));
    retrieval.indexNext();
    var suggestion = advice.advise(admin, open, 0);
    assertFalse(suggestion.resolution().isBlank());
    assertFalse(suggestion.summary().isBlank());
    assertEquals(resolved, suggestion.similar().getFirst().ticketId());
    System.out.println(
        "Verified real embeddings, quoted answer, saved turn, ticket summary, proposed fix and"
            + " similar incident.");
  }

  long ticket(Account admin, boolean done) {
    return db.queryForObject(
        """
        insert into tickets(title,description,category,priority,status,owner_id,assignee_id,created_at,updated_at,due_at,resolved_at)
        values('VPN connection failed','I cannot connect to Northstar VPN after changing gateways.','NETWORK','HIGH',?,?,?,now(),now(),now()+interval '8 hours',case when ? then now() end) returning id
        """,
        Long.class,
        done ? "RESOLVED" : "OPEN",
        admin.id,
        admin.id,
        done);
  }
}
