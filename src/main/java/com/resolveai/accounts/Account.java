package com.resolveai.accounts;

import static com.resolveai.common.Api.forbidden;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account {
  public enum Role {
    EMPLOYEE,
    ENGINEER,
    ADMIN
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  public String name;
  String email;
  String passwordHash;

  @Enumerated(EnumType.STRING)
  public Role role;

  public boolean active = true;
  long authRevision;
  @Version long version;

  public boolean staff() {
    return role != Role.EMPLOYEE;
  }

  public void requireStaff() {
    if (!staff()) throw forbidden();
  }

  public void requireAdmin() {
    if (role != Role.ADMIN) throw forbidden();
  }

  public record View(long id, String name, String email, Role role, boolean active, long version) {}

  public View view() {
    return new View(id, name, email, role, active, version);
  }
}
