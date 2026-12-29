package com.papermarkets.user;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

/** Logs a user in on the current connection. */
@Component
public class SessionStarter {

  private final SecurityContextRepository contexts;
  private final CsrfTokenRepository csrfTokens;

  SessionStarter(SecurityContextRepository contexts, CsrfTokenRepository csrfTokens) {
    this.contexts = contexts;
    this.csrfTokens = csrfTokens;
  }

  public void start(CurrentUser user, HttpServletRequest request, HttpServletResponse response) {
    // An id that existed before login may be known to an attacker, so it is always replaced.
    HttpSession old = request.getSession(false);
    if (old != null) {
      old.invalidate();
    }
    request.getSession(true);
    csrfTokens.saveToken(null, request, response);

    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(
            user, null, AuthorityUtils.createAuthorityList("ROLE_USER")));
    SecurityContextHolder.setContext(context);
    contexts.saveContext(context, request, response);
  }
}
