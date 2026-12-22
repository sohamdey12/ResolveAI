package com.resolveai.accounts;

import com.resolveai.audit.Audit;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class Provisioning implements ApplicationRunner {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final Audit audit;

  @Value("${resolve.admin-email}")
  String email;

  @Value("${resolve.admin-password}")
  String password;

  @Value("${resolve.demo-password}")
  String demo;

  Provisioning(JdbcTemplate db, BCryptPasswordEncoder encoder, Audit audit) {
    this.db = db;
    this.encoder = encoder;
    this.audit = audit;
  }

  @Transactional
  public void run(ApplicationArguments args) {
    if (!email.isBlank() && !password.isBlank()) {
      String login = email.strip().toLowerCase(Locale.ROOT);
      if (!login.matches("[^@\\s]+@[^@\\s]+") || login.length() > 180)
        throw new IllegalArgumentException("Invalid admin email");
      if (Boolean.FALSE.equals(
          db.queryForObject(
              "select exists(select from accounts where email=?)", Boolean.class, login))) {
        if (db.update(
                """
                insert into accounts(email,name,password_hash,role) values(?,'Desk Admin',?,'ADMIN')
                on conflict(email) do nothing
                """,
                login,
                encoder.encode(People.password(password)))
            > 0) audit.record(null, "Provisioned administrator", "Accounts");
      }
    }
    if (demo.isBlank() || db.update("insert into demo_seed values(1) on conflict do nothing") == 0)
      return;
    String hash = encoder.encode(People.password(demo));
    long owner = seedAccount("employee", "Maya Chen", "EMPLOYEE", hash);
    long engineer = seedAccount("engineer", "Eli Brooks", "ENGINEER", hash);
    long second = seedAccount("support", "Nina Patel", "ENGINEER", hash);
    db.update(
        """
        insert into articles(title,body,category,state,author_id,updated_at) values
        ('Reconnect to the company VPN',E'Confirm your internet connection works before opening the VPN client.\\n\\n1. Disconnect the current session.\\n2. Choose the corporate gateway and sign in.\\n3. Approve the sign-in on your registered device.\\n\\nIf it fails again, include the error code in a Network ticket.','NETWORK','PUBLISHED',?,now()),
        ('Request access to a shared drive','Open an Access ticket with the drive name, the level of access you need and the name of your team lead. Never include passwords or recovery codes.','ACCESS','PUBLISHED',?,now()),
        ('Set up a meeting room display','Connect the USB-C dock, choose the display input, then select Duplicate in your display settings. Disconnect the dock when the meeting ends.','HARDWARE','PUBLISHED',?,now())
        """,
        engineer,
        second,
        engineer);
    String[] titles = {
      "VPN disconnects during calls",
      "Shared drive permission denied",
      "Laptop battery drains quickly",
      "Calendar invite sync delayed",
      "Guest Wi-Fi unavailable on floor 3",
      "Second monitor flickers",
      "Unable to open design files",
      "New hire needs finance access",
      "Docking station not charging",
      "Mail search stuck indexing",
      "Conference room network offline",
      "Reset access to payroll portal",
      "Cannot print shipping labels",
      "Video client update fails",
      "Network latency in west office",
      "Missing folder permissions"
    };
    String[] categories = {
      "NETWORK",
      "ACCESS",
      "HARDWARE",
      "SOFTWARE",
      "NETWORK",
      "HARDWARE",
      "SOFTWARE",
      "ACCESS",
      "HARDWARE",
      "SOFTWARE",
      "NETWORK",
      "ACCESS",
      "HARDWARE",
      "SOFTWARE",
      "NETWORK",
      "ACCESS"
    };
    var fixes =
        java.util.Map.of(
            "Laptop battery drains quickly",
                "Replaced the worn battery and checked runtime on a full charge.",
            "Calendar invite sync delayed",
                "Refreshed the calendar subscription and verified a new invitation.",
            "Guest Wi-Fi unavailable on floor 3",
                "Restored the guest network on the floor 3 access point and tested connectivity.",
            "New hire needs finance access",
                "Added the approved finance group and verified read access.",
            "Docking station not charging",
                "Replaced the dock power adapter and verified laptop charging.",
            "Mail search stuck indexing",
                "Rebuilt the local mail index and confirmed recent messages appear.",
            "Cannot print shipping labels", "Cleared a stalled print job and printed a test label.",
            "Video client update fails",
                "Repaired the video client and verified the updated version.",
            "Network latency in west office",
                "Replaced a faulty uplink cable and verified normal latency.");
    for (int i = 0; i < titles.length; i++) {
      String status =
          i % 5 == 0 ? "OPEN" : i % 5 == 1 ? "IN_PROGRESS" : i % 5 == 2 ? "RESOLVED" : "CLOSED";
      String priority = new String[] {"HIGH", "MEDIUM", "LOW", "CRITICAL", "MEDIUM"}[i % 5];
      boolean done = status.equals("RESOLVED") || status.equals("CLOSED");
      long tech = i % 2 == 0 ? engineer : second;
      var start = java.time.Instant.now().minusSeconds((i * i * 3L + 1) * 3600);
      var end = done ? start.plusSeconds((i % 6 + 1) * 3600L) : null;
      Long id =
          db.queryForObject(
              """
              insert into tickets(title,description,category,priority,status,owner_id,assignee_id,created_at,updated_at,due_at,resolved_at)
              select ?,?,?,priority,?,?,?,?,?,cast(? as timestamptz)+hours*interval '1 hour',? from policies where priority=? returning id
              """,
              Long.class,
              titles[i],
              titles[i] + ". This affects my work at Northstar Labs. Please help investigate.",
              categories[i],
              status,
              owner,
              status.equals("OPEN") ? null : tech,
              java.sql.Timestamp.from(start),
              java.sql.Timestamp.from(done ? end : start),
              java.sql.Timestamp.from(start),
              done ? java.sql.Timestamp.from(end) : null,
              priority);
      db.update(
          "insert into ticket_events(ticket_id,actor_id,kind,body,created_at)"
              + " values(?,?,'OPENED','Ticket created',?)",
          id,
          owner,
          java.sql.Timestamp.from(start));
      if (done)
        db.update(
            "insert into ticket_events(ticket_id,actor_id,kind,body,created_at)"
                + " values(?,?,'RESOLVED',?,?)",
            id,
            tech,
            java.util.Objects.requireNonNull(fixes.get(titles[i])),
            java.sql.Timestamp.from(end));
    }
    audit.record(null, "Loaded demo data", "Northstar Labs");
  }

  private long seedAccount(String login, String name, String role, String hash) {
    return db.queryForObject(
        "insert into accounts(email,name,password_hash,role) values(?,?,?,?) returning id",
        Long.class,
        login + "@resolve.example",
        name,
        hash,
        role);
  }
}
