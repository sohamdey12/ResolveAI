package com.resolveai.accounts;

import static com.resolveai.accounts.Account.*;
import static com.resolveai.common.Api.*;

import com.resolveai.audit.Audit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Transactional
class People {
  final Accounts accounts;
  final BCryptPasswordEncoder encoder;
  final Audit audit;
  final JdbcTemplate db;

  People(Accounts accounts, BCryptPasswordEncoder encoder, Audit audit, JdbcTemplate db) {
    this.accounts = accounts;
    this.encoder = encoder;
    this.audit = audit;
    this.db = db;
  }

  record Profile(
      @NotBlank @Size(max = 80) String name,
      @NotNull Long version,
      String currentPassword,
      String password) {}

  record Create(
      @NotBlank @Size(max = 80) String name,
      @Email @NotBlank @Size(max = 180) String email,
      @NotNull Role role,
      @NotBlank String password) {}

  record Settings(
      @NotNull Role role, @NotNull Boolean active, @NotNull Long version, String password) {}

  record Engineer(long id, String name) {}

  @GetMapping("/me")
  View me(@RequestAttribute Account actor) {
    return actor.view();
  }

  @GetMapping("/users")
  List<View> users() {
    return accounts.findAll(Sort.by("name")).stream().map(Account::view).toList();
  }

  @GetMapping("/engineers")
  List<Engineer> engineers() {
    return accounts.findAll(Sort.by("name")).stream()
        .filter(a -> a.active && a.staff())
        .map(a -> new Engineer(a.id, a.name))
        .toList();
  }

  @PostMapping("/users")
  View create(@RequestAttribute Account actor, @Valid @RequestBody Create data) {
    Account a = new Account();
    a.name = data.name.strip();
    a.email = data.email.strip().toLowerCase(Locale.ROOT);
    a.role = data.role;
    a.passwordHash = encoder.encode(password(data.password));
    accounts.saveAndFlush(a);
    audit.record(actor, "Created " + a.role, "Account #" + a.id);
    return a.view();
  }

  static String password(String value) {
    if (value == null
        || value.isBlank()
        || value.length() < 12
        || value.getBytes(StandardCharsets.UTF_8).length > 72)
      throw bad("Use at least 12 characters and at most 72 bytes for the password.");
    return value;
  }

  @PutMapping("/users/{id}")
  View change(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Settings s) {
    if (actor.id == id) throw bad("Use your profile to edit your own account.");
    Account a = accounts.findById(id).orElseThrow(() -> missing());
    check(a.version, s.version);
    if ((!s.active || s.role == Role.EMPLOYEE)
        && Boolean.TRUE.equals(
            db.queryForObject(
                "select exists(select 1 from tickets where assignee_id=? and resolved_at is null)",
                Boolean.class,
                id))) throw bad("Reassign this person's active tickets first.");
    a.role = s.role;
    a.active = s.active;
    a.authRevision++;
    if (s.password != null && !s.password.isEmpty()) {
      a.passwordHash = encoder.encode(password(s.password));
      audit.record(actor, "Reset password", "Account #" + id);
    }
    accounts.flush();
    audit.record(actor, (a.active ? "Enabled " : "Disabled ") + a.role, "Account #" + id);
    return a.view();
  }

  @PutMapping("/me")
  View profile(@RequestAttribute Account actor, @Valid @RequestBody Profile data) {
    Account a = accounts.findById(actor.id).orElseThrow();
    check(a.version, data.version);
    a.name = data.name.strip();
    if (data.password != null && !data.password.isEmpty()) {
      if (data.currentPassword == null || !encoder.matches(data.currentPassword, a.passwordHash))
        throw bad("Current password is incorrect.");
      a.passwordHash = encoder.encode(password(data.password));
      a.authRevision++;
      audit.record(actor, "Changed password", "Account #" + a.id);
    }
    accounts.flush();
    audit.record(actor, "Updated profile", "Account #" + a.id);
    return a.view();
  }
}
