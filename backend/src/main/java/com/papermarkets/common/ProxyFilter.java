package com.papermarkets.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * In production every API call comes through the frontend's proxy, which adds a shared secret. Only
 * then is the visitor's address from the proxy believed. Without this, anyone could call the server
 * directly and send a new address each time to get around the rate limits.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
class ProxyFilter extends OncePerRequestFilter {

  static final String SECRET_HEADER = "X-Proxy-Secret";
  static final String ADDRESS_HEADER = "X-Real-IP";

  private final byte[] secret;
  private final JsonMapper json;

  /** An empty secret turns this off, for local use. */
  ProxyFilter(@Value("${app.proxy-secret:}") String secret, JsonMapper json) {
    this.secret = secret.getBytes(StandardCharsets.UTF_8);
    this.json = json;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return secret.length == 0 || !request.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String given = request.getHeader(SECRET_HEADER);
    if (given == null || !MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), secret)) {
      Problems.write(
          response,
          Problems.of(HttpStatus.FORBIDDEN, "DIRECT_ACCESS", "Please use the website."),
          json);
      return;
    }
    String address = request.getHeader(ADDRESS_HEADER);
    chain.doFilter(
        address == null || address.isBlank()
            ? request
            : new HttpServletRequestWrapper(request) {
              @Override
              public String getRemoteAddr() {
                return address;
              }
            },
        response);
  }
}
