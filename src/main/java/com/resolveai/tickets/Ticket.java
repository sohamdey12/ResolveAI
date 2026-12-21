package com.resolveai.tickets;

import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "tickets")
public class Ticket {
  public enum Category {
    HARDWARE,
    SOFTWARE,
    NETWORK,
    ACCESS,
    OTHER
  }

  public enum Priority {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW
  }

  public enum Status {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    CLOSED
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String title, description;

  @ManyToOne(optional = false)
  Account owner;

  @ManyToOne Account assignee;

  @Enumerated(EnumType.STRING)
  Category category;

  @Enumerated(EnumType.STRING)
  Priority priority;

  @Enumerated(EnumType.STRING)
  Status status = Status.OPEN;

  Instant createdAt, updatedAt, dueAt, resolvedAt;
  @Version long version;

  boolean owns(Account actor) {
    return owner.id.equals(actor.id);
  }

  void transition(Account actor, Status next, String note, Instant now) {
    if (next == Status.CLOSED || next == Status.IN_PROGRESS && status == Status.RESOLVED) {
      if (!owns(actor) && actor.role != Account.Role.ADMIN) throw forbidden();
    } else {
      actor.requireStaff();
      if (actor.role != Account.Role.ADMIN && (assignee == null || !assignee.id.equals(actor.id)))
        throw bad("Assign this ticket to yourself first.");
    }
    boolean allowed =
        switch (status) {
          case OPEN -> next == Status.IN_PROGRESS;
          case IN_PROGRESS -> next == Status.RESOLVED;
          case RESOLVED -> next == Status.CLOSED || next == Status.IN_PROGRESS;
          case CLOSED -> false;
        };
    if (!allowed) throw bad("Invalid status change.");
    if ((next == Status.RESOLVED || status == Status.RESOLVED && next == Status.IN_PROGRESS)
        && (note == null || note.isBlank())) throw bad("Add a resolution or a reopening reason.");
    if (next == Status.IN_PROGRESS) {
      if (assignee == null || !assignee.active || !assignee.staff())
        throw bad("An active support assignee is required.");
      resolvedAt = null;
    }
    if (next == Status.RESOLVED) resolvedAt = now;
    status = next;
    updatedAt = now;
  }

  record View(
      long id,
      String title,
      String description,
      Category category,
      Priority priority,
      Status status,
      long ownerId,
      String owner,
      Long assigneeId,
      String assignee,
      Instant createdAt,
      Instant updatedAt,
      Instant dueAt,
      Instant resolvedAt,
      boolean overdue,
      long version) {}

  View view() {
    return new View(
        id,
        title,
        description,
        category,
        priority,
        status,
        owner.id,
        owner.name,
        assignee == null ? null : assignee.id,
        assignee == null ? null : assignee.name,
        createdAt,
        updatedAt,
        dueAt,
        resolvedAt,
        resolvedAt == null && dueAt.isBefore(Instant.now()),
        version);
  }
}
