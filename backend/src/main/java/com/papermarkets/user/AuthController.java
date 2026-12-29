package com.papermarkets.user;

import com.papermarkets.common.ApiException;
import com.papermarkets.common.RateLimiter;
import com.papermarkets.user.dto.LoginRequest;
import com.papermarkets.user.dto.MeResponse;
import com.papermarkets.user.dto.SignupRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  private static final Logger log = LoggerFactory.getLogger(AuthController.class);

  private final UserService users;
  private final RateLimiter limiter;
  private final SessionStarter sessions;
  private final CsrfTokenRepository csrfTokens;

  AuthController(
      UserService users,
      RateLimiter limiter,
      SessionStarter sessions,
      CsrfTokenRepository csrfTokens) {
    this.users = users;
    this.limiter = limiter;
    this.sessions = sessions;
    this.csrfTokens = csrfTokens;
  }

  /** Reading the token makes Spring Security write the XSRF-TOKEN cookie. */
  @GetMapping("/csrf")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void csrf(CsrfToken token) {
    token.getToken();
  }

  @PostMapping("/signup")
  @ResponseStatus(HttpStatus.CREATED)
  MeResponse signUp(
      @Valid @RequestBody SignupRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    limiter.checkSignup(request.getRemoteAddr());
    return startSession(users.signUp(body), request, response);
  }

  @PostMapping("/login")
  MeResponse logIn(
      @Valid @RequestBody LoginRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    limiter.checkLogin(request.getRemoteAddr(), body.username());
    try {
      return startSession(users.authenticate(body), request, response);
    } catch (ApiException e) {
      // No username: people sometimes type their password into that field.
      log.atWarn().addKeyValue("address", request.getRemoteAddr()).log("login failed");
      throw e;
    }
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logOut(HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    SecurityContextHolder.clearContext();
    csrfTokens.saveToken(null, request, response);
  }

  @GetMapping("/me")
  MeResponse me(@AuthenticationPrincipal CurrentUser user) {
    return users.me(user);
  }

  private MeResponse startSession(
      CurrentUser user, HttpServletRequest request, HttpServletResponse response) {
    sessions.start(user, request, response);
    return users.me(user);
  }
}
