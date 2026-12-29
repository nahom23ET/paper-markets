package com.papermarkets.support;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** A signed-up user with a real session cookie, so tests go through the real security chain. */
public final class TestUser {

  public static final String PASSWORD = "correct horse battery";

  private final MockMvc mvc;
  private final Cookie session;
  public final String name;

  private TestUser(MockMvc mvc, String name, Cookie session) {
    this.mvc = mvc;
    this.name = name;
    this.session = session;
  }

  public static TestUser signUp(MockMvc mvc) throws Exception {
    String name = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    Cookie session =
        mvc.perform(
                MockMvcRequestBuilders.post("/api/v1/auth/signup")
                    .with(Csrf.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(credentials(name, PASSWORD)))
            .andReturn()
            .getResponse()
            .getCookie("PM_SESSION");
    if (session == null) {
      throw new IllegalStateException("Sign up did not start a session");
    }
    return new TestUser(mvc, name, session);
  }

  public static TestUser of(MockMvc mvc, String name, Cookie session) {
    return new TestUser(mvc, name, session);
  }

  public static String credentials(String username, String password) {
    return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
  }

  public ResultActions get(String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(url).cookie(session));
  }

  public ResultActions post(String url, String json) throws Exception {
    return send(MockMvcRequestBuilders.post(url), json);
  }

  public ResultActions delete(String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.delete(url).cookie(session).with(Csrf.token()));
  }

  public ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
    return mvc.perform(
        request
            .cookie(session)
            .with(Csrf.token())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
  }

  public Cookie session() {
    return session;
  }
}
