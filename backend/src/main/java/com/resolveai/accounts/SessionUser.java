package com.resolveai.accounts;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

public class SessionUser extends User {
  public final long id;
  final long revision;

  SessionUser(Account a) {
    super(
        a.email,
        a.passwordHash,
        a.active,
        true,
        true,
        true,
        AuthorityUtils.createAuthorityList("ROLE_" + a.role));
    id = a.id;
    revision = a.authRevision;
  }
}
