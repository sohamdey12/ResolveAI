package com.resolveai.tickets;

import static com.resolveai.tickets.Ticket.Status.*;
import static org.junit.jupiter.api.Assertions.*;

import com.resolveai.accounts.Account;
import java.time.Instant;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;

class TicketTest {
  Ticket t = new Ticket();
  Account owner = new Account(), tech = new Account();
  Instant now = Instant.now();

  @BeforeEach
  void setup() {
    owner.id = 1L;
    owner.role = Account.Role.EMPLOYEE;
    tech.id = 2L;
    tech.role = Account.Role.ENGINEER;
    t.owner = owner;
    t.assignee = tech;
    t.dueAt = now.plusSeconds(60);
  }

  @Test
  void noSkippingOrUnauthorizedStart() {
    assertThrows(ResponseStatusException.class, () -> t.transition(tech, RESOLVED, "done", now));
    assertThrows(ResponseStatusException.class, () -> t.transition(owner, IN_PROGRESS, null, now));
    assertEquals(OPEN, t.status);
  }

  @Test
  void reopeningKeepsDeadlineAndRequiresReason() {
    t.transition(tech, IN_PROGRESS, null, now);
    assertThrows(ResponseStatusException.class, () -> t.transition(tech, RESOLVED, " ", now));
    t.transition(tech, RESOLVED, "repaired", now);
    assertThrows(ResponseStatusException.class, () -> t.transition(owner, IN_PROGRESS, "", now));
    assertThrows(
        ResponseStatusException.class, () -> t.transition(tech, IN_PROGRESS, "again", now));
    t.transition(owner, IN_PROGRESS, "problem persists", now);
    assertNull(t.resolvedAt);
    assertEquals(now.plusSeconds(60), t.dueAt);
  }

  @Test
  void closureIsFinal() {
    t.transition(tech, IN_PROGRESS, null, now);
    t.transition(tech, RESOLVED, "repaired", now);
    t.transition(owner, CLOSED, null, now);
    assertThrows(
        ResponseStatusException.class, () -> t.transition(owner, IN_PROGRESS, "again", now));
    assertEquals(now, t.resolvedAt);
  }
}
