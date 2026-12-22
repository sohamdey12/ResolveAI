package com.resolveai.tickets;

import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "RESOLVE_INTEGRATION", matches = "true")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.datasource.url=jdbc:postgresql://localhost:55438/resolveai_test",
      "spring.datasource.username=resolveai",
      "spring.datasource.password=${POSTGRES_PASSWORD}",
      "server.servlet.session.cookie.secure=false",
      "resolve.admin-email=admin@test.example",
      "resolve.admin-password=${POSTGRES_PASSWORD}",
      "resolve.demo-password=${POSTGRES_PASSWORD}",
      "resolve.escalation-delay=3600000",
      "resolve.ai-enabled=false"
    })
class DeskIntegrationTest {
  @LocalServerPort int port;
  @Autowired JdbcTemplate db;
  @Autowired Policies policies;
  final JsonMapper json = new JsonMapper();

  class Client {
    HttpClient client =
        HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .build();

    JsonNode send(String method, String path, Object payload, int expected) throws Exception {
      var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/" + path));
      if (payload != null) {
        String token = send("GET", "csrf", null, 200).get("token").asString();
        boolean login = path.equals("login");
        req.header("X-CSRF-TOKEN", token)
            .header(
                "Content-Type", login ? "application/x-www-form-urlencoded" : "application/json");
        req.method(
            method,
            HttpRequest.BodyPublishers.ofString(
                login ? (String) payload : json.writeValueAsString(payload)));
      } else req.method(method, HttpRequest.BodyPublishers.noBody());
      var res = client.send(req.build(), HttpResponse.BodyHandlers.ofString());
      assertEquals(expected, res.statusCode(), method + " " + path);
      return res.body().isBlank() ? null : json.readTree(res.body());
    }

    Client login(String email) throws Exception {
      send(
          "POST",
          "login",
          "email="
              + email
              + "&password="
              + URLEncoder.encode(
                  System.getenv("POSTGRES_PASSWORD"), java.nio.charset.StandardCharsets.UTF_8),
          204);
      return this;
    }

    JsonNode get(String path) throws Exception {
      return send("GET", path, null, 200);
    }

    JsonNode create() throws Exception {
      return send(
          "POST",
          "tickets",
          Map.of(
              "title",
              "Lost access",
              "description",
              "Missing group",
              "category",
              "ACCESS",
              "priority",
              "HIGH"),
          200);
    }
  }

  @Test
  void disabledAccountLosesAccessOnTheNextRequest() throws Exception {
    String login = "support@resolve.example";
    var staff = new Client().login(login);
    staff.send("GET", "users", null, 403);
    staff.send("DELETE", "ai/history", null, 403);
    try {
      db.update("update accounts set active=false where email=?", login);
      staff.send("GET", "ai/history", null, 401);
    } finally {
      db.update("update accounts set active=true where email=?", login);
    }
    staff.send("GET", "me", null, 401);
  }

  @Test
  void sessionCsrfAndScopes() throws Exception {
    Client anonymous = new Client();
    anonymous.send("GET", "me", null, 401);
    anonymous.send("GET", "ai/history", null, 401);
    Client employee = anonymous.login("employee@resolve.example");
    assertFalse(employee.get("ai/status").get("enabled").asBoolean());
    employee.send("POST", "ai/ask", Map.of("question", "VPN", "demo", true), 503);
    employee.send(
        "POST",
        "ai/classify",
        Map.of("title", "Wi-Fi", "description", "Offline", "demo", false),
        400);
    employee.send("GET", "ai/sources", null, 403);
    employee.send("POST", "ai/lookup", null, 403);
    employee.send("POST", "tickets", null, 403);
    employee.send("GET", "users", null, 403);
    employee.send("GET", "reports/export", null, 403);
    employee.send("POST", "tickets", Map.of(), 400);
    var admin = new Client().login("admin@test.example");
    var ticket = admin.create();
    employee.send("GET", "tickets/" + ticket.get("id"), null, 404);
    employee.send(
        "POST", "tickets/" + ticket.get("id") + "/comments", Map.of("body", "hello"), 404);
    assertEquals(0, employee.get("tickets?q=" + ticket.get("id")).get("total").asInt());
    assertEquals(14, employee.get("dashboard").get("trend").size());
    employee.send("POST", "logout", Map.of(), 204);
    employee.send("GET", "me", null, 401);
  }

  @Test
  void ticketWorkflowAndOptimisticLocking() throws Exception {
    Client employee = new Client().login("employee@resolve.example"),
        tech = new Client().login("engineer@resolve.example");
    var item = employee.create();
    String path = "tickets/" + item.get("id");
    var route =
        Map.of(
            "assigneeId",
            tech.get("me").get("id"),
            "category",
            "ACCESS",
            "priority",
            "HIGH",
            "version",
            0);
    employee.send("PUT", path, route, 403);
    tech.send("PUT", path, route, 200);
    tech.send("PUT", path, route, 409);
    tech.send("POST", path + "/status", Map.of("status", "IN_PROGRESS", "version", 1), 200);
    employee.send("POST", path + "/comments", Map.of("body", "Still blocked"), 200);
    tech.send(
        "POST",
        path + "/status",
        Map.of("status", "RESOLVED", "version", 3, "note", "Mapped group"),
        200);
    employee.send(
        "POST",
        path + "/status",
        Map.of("status", "IN_PROGRESS", "version", 4, "note", "Access failed"),
        200);
    assertEquals(6, employee.get(path).get("events").size());
    db.update(
        "update tickets set due_at=now()-interval '1 hour' where id=?", item.get("id").asLong());
    policies.escalate();
    policies.escalate();
    assertEquals(
        1,
        db.queryForObject(
            "select count(*) from ticket_events where kind='ESCALATED' and ticket_id=?",
            Integer.class,
            item.get("id").asLong()));
  }

  @Test
  void draftsHiddenAndPoliciesProtected() throws Exception {
    var tech = new Client().login("engineer@resolve.example");
    var employee = new Client().login("employee@resolve.example");
    var article =
        tech.send(
            "POST",
            "articles",
            Map.of(
                "title", "Internal draft", "body", "draft", "category", "ACCESS", "state", "DRAFT"),
            200);
    assertFalse(employee.get("articles").toString().contains("Internal draft"));
    tech.send("PUT", "policies/LOW", Map.of("hours", 6, "version", 0), 403);
    tech.send("GET", "audit", null, 403);
    tech.send(
        "PUT",
        "articles/" + article.get("id"),
        Map.of(
            "title",
            "Guide",
            "body",
            "Published text",
            "category",
            "ACCESS",
            "state",
            "PUBLISHED",
            "version",
            0),
        200);
    assertTrue(employee.get("articles").toString().contains("Published text"));
  }
}
