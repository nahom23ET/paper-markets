package com.papermarkets.demo;

import com.papermarkets.common.RateLimiter;
import com.papermarkets.user.CurrentUser;
import com.papermarkets.user.SessionStarter;
import com.papermarkets.user.UserService;
import com.papermarkets.user.dto.MeResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnBooleanProperty("app.demo.enabled")
class DemoController {

  private final DemoService demo;
  private final UserService users;
  private final SessionStarter sessions;
  private final RateLimiter limiter;

  DemoController(
      DemoService demo, UserService users, SessionStarter sessions, RateLimiter limiter) {
    this.demo = demo;
    this.users = users;
    this.sessions = sessions;
    this.limiter = limiter;
  }

  /** Creates a new demo account and logs the visitor in to it. */
  @PostMapping("/api/v1/auth/demo")
  @ResponseStatus(HttpStatus.CREATED)
  MeResponse start(HttpServletRequest request, HttpServletResponse response) {
    limiter.checkDemo(request.getRemoteAddr());
    CurrentUser user = demo.create();
    sessions.start(user, request, response);
    return users.me(user);
  }
}
