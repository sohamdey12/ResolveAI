package com.resolveai.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.resolveai.accounts.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfEnvironmentVariable(named = "RESOLVE_INTEGRATION", matches = "true")
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:postgresql://localhost:55438/resolveai_test",
      "spring.datasource.username=resolveai",
      "spring.datasource.password=${POSTGRES_PASSWORD}",
      "resolve.admin-email=admin@test.example",
      "resolve.admin-password=${POSTGRES_PASSWORD}",
      "resolve.demo-password=${POSTGRES_PASSWORD}",
      "resolve.index-delay=3600000"
    })
@Transactional
class AiIntegrationTest {
  @Autowired JdbcTemplate db;
  @Autowired Accounts accounts;
  @Autowired SourceReview approval;
  @Autowired Retrieval retrieval;
  @Autowired TicketAdvice advice;
  @Autowired TicketLookups tools;
  @Autowired Conversations memory;
  @Autowired Troubleshooting assistant;
  @MockitoBean Gemini model;
  Account admin, employee, tech;
  long article;

  @BeforeEach
  void fixture() {
    admin = accounts.findByEmail("admin@test.example").orElseThrow();
    employee = accounts.findByEmail("employee@resolve.example").orElseThrow();
    tech = accounts.findByEmail("engineer@resolve.example").orElseThrow();
    article =
        db.queryForObject(
            """
            insert into articles(title,body,category,state,author_id,updated_at)
            values ('VPN help','Choose the corporate gateway.','NETWORK','PUBLISHED',?,now()) returning id
            """,
            Long.class,
            admin.id);
    when(model.available()).thenReturn(true);
    float[] vector = new float[768];
    vector[0] = 1;
    when(model.embed(anyString())).thenReturn(vector);
  }

  SourceReview.Approval articleApproval() {
    return new SourceReview.Approval(SourceReview.Kind.ARTICLE, article, 0L, null, true);
  }

  @Test
  void approvalFailureRetryMemoryAndArchival() {
    assertThrows(
        ResponseStatusException.class, () -> approval.approve(employee, articleApproval()));
    approval.approve(tech, articleApproval());
    var vec = new float[768];
    vec[0] = 1;
    when(model.embed(anyString())).thenThrow(Gemini.quota()).thenReturn(vec);
    retrieval.indexNext();
    var source =
        approval.list(admin).stream()
            .filter(s -> s.articleId() != null && s.articleId() == article)
            .findFirst()
            .orElseThrow();
    assertEquals(1, source.failed());
    assertTrue(retrieval.search(employee, "vpn", null).isEmpty());
    approval.retry(admin, source.sourceId());
    retrieval.indexNext();
    var hit = retrieval.search(employee, "vpn", null).getFirst();
    assertEquals(article, hit.articleId());
    var citation =
        new Conversations.Citation(hit.chunkId(), article, null, hit.title(), hit.passage());
    for (int i = 0; i < 9; i++)
      memory.remember(
          employee, new Conversations.Turn("question " + i, "answer", List.of(citation)));
    assertEquals(6, memory.recent(employee).size());
    assertEquals("question 3", memory.recent(employee).getFirst().question());
    assertTrue(memory.recent(admin).isEmpty());
    db.update("update articles set state='ARCHIVED' where id=?", article);
    assertTrue(memory.recent(employee).isEmpty());
    assertTrue(retrieval.search(employee, "vpn", null).isEmpty());
    assertThrows(ResponseStatusException.class, () -> approval.approve(admin, articleApproval()));
  }

  @Test
  void onlyAdminReviewedResolutionsAreSearchableAndOnlyByStaff() {
    long id =
        db.queryForObject(
            "select id from tickets where status='RESOLVED' order by id limit 1", Long.class);
    var input =
        new SourceReview.Approval(
            SourceReview.Kind.RESOLUTION,
            id,
            0L,
            "Repaired the laptop charger and verified power.",
            true);
    assertThrows(ResponseStatusException.class, () -> approval.approve(tech, input));
    approval.approve(admin, input);
    retrieval.indexNext();
    assertTrue(retrieval.search(employee, "laptop", null).isEmpty());
    assertEquals(id, retrieval.search(tech, "laptop", null).getFirst().ticketId());
    assertTrue(retrieval.search(tech, "laptop", id).isEmpty());
    db.update("update tickets set status='IN_PROGRESS',resolved_at=null where id=?", id);
    assertTrue(retrieval.search(tech, "laptop", null).isEmpty());
  }

  @Test
  void unrelatedPassagesCannotGroundAnAnswer() {
    approval.approve(tech, articleApproval());
    retrieval.indexNext();
    float[] unrelated = new float[768];
    unrelated[1] = 1;
    when(model.embed(anyString())).thenReturn(unrelated);
    assertTrue(
        assistant.ask(employee, "How do I replace a printer cartridge?").citations().isEmpty());
    verify(model, never()).json(anyString(), anyString());
    assertTrue(memory.recent(employee).isEmpty());
  }

  @Test
  void identityBoundTools() {
    long id =
        db.queryForObject(
            "select id from tickets where owner_id=? order by id limit 1", Long.class, employee.id);
    String q = "Status #" + id;
    var args = "{\"ticketId\":" + id + "}";
    when(model.select(eq(q), any(ToolCallback[].class)))
        .thenReturn(new ToolCall("1", "function", "ticketStatus", args));
    assertEquals(id, tools.answer(employee, q).tickets().getFirst().id());
    db.update("update tickets set owner_id=? where id=?", admin.id, id);
    assertEquals(
        404,
        assertThrows(ResponseStatusException.class, () -> tools.answer(employee, q))
            .getStatusCode()
            .value());
    assertThrows(ResponseStatusException.class, () -> advice.advise(employee, id, 0));
    when(model.select(anyString(), any(ToolCallback[].class)))
        .thenReturn(
            new ToolCall("2", "function", "listMyTickets", "{}"),
            new ToolCall("3", "function", "deleteTicket", args),
            new ToolCall("4", "function", "ticketSla", args));
    assertTrue(
        tools.answer(employee, "My requests").tickets().stream().noneMatch(t -> t.id() == id));
    assertThrows(ResponseStatusException.class, () -> tools.answer(admin, q));
    assertThrows(ResponseStatusException.class, () -> tools.answer(admin, "check SLA"));
  }
}
