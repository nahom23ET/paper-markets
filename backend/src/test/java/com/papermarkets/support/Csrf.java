package com.papermarkets.support;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Sends the CSRF cookie and the matching header, exactly like the frontend. Spring's own test
 * helper swaps the token repository out, which would hide mistakes in ours.
 */
public final class Csrf {

  private Csrf() {}

  public static RequestPostProcessor token() {
    return request -> {
      String token = UUID.randomUUID().toString();
      Cookie[] existing = request.getCookies() == null ? new Cookie[0] : request.getCookies();
      request.setCookies(
          Stream.concat(Stream.of(existing), Stream.of(new Cookie("XSRF-TOKEN", token)))
              .toArray(Cookie[]::new));
      request.addHeader("X-XSRF-TOKEN", token);
      return request;
    };
  }
}
