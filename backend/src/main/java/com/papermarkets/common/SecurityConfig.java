package com.papermarkets.common;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class SecurityConfig {

  /** The API documentation is the only page this server has. Its library sets inline styles. */
  private static final String DOCS_CSP =
      "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:;"
          + " object-src 'none'; base-uri 'none'; frame-ancestors 'none'";

  private static final String API_CSP =
      "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

  private final JsonMapper json;

  SecurityConfig(JsonMapper json) {
    this.json = json;
  }

  @Bean
  SecurityFilterChain api(
      HttpSecurity http, SecurityContextRepository contexts, CsrfTokenRepository csrfTokens)
      throws Exception {
    return http.authorizeHttpRequests(auth ->
            auth.requestMatchers("/actuator/health/**")
                .permitAll()
                .requestMatchers(HttpMethod.POST, WakeController.PATH)
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/openapi/**", "/api/v1/docs/**")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/swagger-ui/**")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/markets/**", "/api/v1/stream/**")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/leaderboard", "/api/v1/auth/csrf")
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/practice/markets/**")
                .permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/signup",
                    "/api/v1/auth/login",
                    "/api/v1/auth/demo")
                .permitAll()
                .requestMatchers("/error")
                .permitAll()
                .anyRequest()
                .authenticated())
        .csrf(csrf ->
            csrf.spa()
                .csrfTokenRepository(csrfTokens)
                // Called by our own scheduler, without cookies.
                .ignoringRequestMatchers(WakeController.PATH))
        .cors(cors -> {})
        .securityContext(ctx -> ctx.securityContextRepository(contexts))
        .formLogin(form -> form.disable())
        .httpBasic(basic -> basic.disable())
        .logout(logout -> logout.disable())
        .requestCache(cache -> cache.disable())
        .headers(headers ->
            headers
                .addHeaderWriter((request, response) ->
                    response.setHeader(
                        "Content-Security-Policy",
                        request.getRequestURI().startsWith("/api/v1/swagger-ui/")
                            ? DOCS_CSP
                            : API_CSP))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
                .frameOptions(frame -> frame.deny())
                .permissionsPolicyHeader(
                    p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()")))
        .exceptionHandling(errors ->
            errors
                .authenticationEntryPoint((request, response, ex) ->
                    Problems.write(
                        response,
                        Problems.of(
                            HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please log in first."),
                        json))
                .accessDeniedHandler((request, response, ex) ->
                    Problems.write(
                        response,
                        Problems.of(
                            HttpStatus.FORBIDDEN, "FORBIDDEN", "This request is not allowed."),
                        json)))
        .build();
  }

  @Bean
  SecurityContextRepository securityContextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  /** Readable by our own scripts on purpose: the frontend copies it into a request header. */
  @Bean
  CsrfTokenRepository csrfTokenRepository(@Value("${app.cookie-secure}") boolean secure) {
    CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    repository.setCookiePath("/");
    repository.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Lax"));
    return repository;
  }

  /** The session id is out of reach for scripts and is only sent over HTTPS (or to localhost). */
  @Bean
  CookieSerializer sessionCookie(@Value("${app.cookie-secure}") boolean secure) {
    DefaultCookieSerializer cookie = new DefaultCookieSerializer();
    cookie.setCookieName("PM_SESSION");
    cookie.setUseHttpOnlyCookie(true);
    cookie.setUseSecureCookie(secure);
    cookie.setSameSite("Lax");
    cookie.setCookiePath("/");
    return cookie;
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  /** Only our own frontend may call the API from a browser with cookies. */
  @Bean
  CorsConfigurationSource corsConfigurationSource(@Value("${app.frontend-origin}") String origin) {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(List.of(origin));
    config.setAllowedMethods(List.of("GET", "POST", "DELETE"));
    config.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "Idempotency-Key"));
    config.setAllowCredentials(true);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", config);
    return source;
  }
}
