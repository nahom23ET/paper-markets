package com.papermarkets.user;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;

/** Who is logged in. This is what the session stores, so it holds nothing secret. */
public record CurrentUser(long id, String username) implements Principal, Serializable {

  @Serial private static final long serialVersionUID = 1L;

  @Override
  public String getName() {
    return username;
  }
}
