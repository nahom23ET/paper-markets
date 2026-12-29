package com.papermarkets.user;

import static com.papermarkets.support.TestUser.credentials;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.papermarkets.IntegrationTest;
import com.papermarkets.support.Csrf;
import com.papermarkets.support.TestUser;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class AuthIT {

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;

  private ResultActions signUp(String username, String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/signup")
            .with(Csrf.token())
            .contentType(MediaType.APPLICATION_JSON)
            .content(credentials(username, password)));
  }

  private ResultActions logIn(String username, String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .with(Csrf.token())
            .contentType(MediaType.APPLICATION_JSON)
            .content(credentials(username, password)));
  }

  @Test
  void signUpGivesStartingCreditsThroughTheLedger() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    user.get("/api/v1/auth/me")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value(user.name))
        .andExpect(jsonPath("$.balance").value(10000.0))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
    List<BigDecimal> entries =
        jdbc.sql(
                """
                SELECT l.amount FROM ledger_entries l JOIN accounts a ON a.id = l.account_id
                JOIN users u ON u.id = a.user_id WHERE u.username = ? AND a.kind = 'MAIN'
                """)
            .param(user.name)
            .query(BigDecimal.class)
            .list();
    assertThat(entries).singleElement().satisfies(a -> assertThat(a).isEqualByComparingTo("10000"));
  }

  @Test
  void sessionCookieIsProtected() throws Exception {
    Cookie session = TestUser.signUp(mvc).session();
    assertThat(session.isHttpOnly()).isTrue();
    assertThat(session.getSecure()).isTrue();
    assertThat(session.getAttribute("SameSite")).isEqualToIgnoringCase("lax");
  }

  @Test
  void passwordsAreStoredAsBCrypt() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    String hash =
        jdbc.sql("SELECT password_hash FROM users WHERE username = ?")
            .param(user.name)
            .query(String.class)
            .single();
    assertThat(hash).startsWith("$2a$12$").doesNotContain(TestUser.PASSWORD);
  }

  @Test
  void refusesWeakInputAndTakenNames() throws Exception {
    signUp("a", "short")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").exists())
        .andExpect(jsonPath("$.errors.password").exists());
    signUp("somebody", "somebody12345").andExpect(jsonPath("$.code").value("PASSWORD_TOO_WEAK"));
    // 40 characters, but 80 bytes. BCrypt would silently ignore the end.
    signUp("somebody", "\u00e9".repeat(40))
        .andExpect(jsonPath("$.code").value("PASSWORD_TOO_LONG"));

    TestUser user = TestUser.signUp(mvc);
    signUp(user.name.toUpperCase(), TestUser.PASSWORD)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
  }

  @Test
  void simultaneousSignUpsCreateOneUser() throws Exception {
    String name = "race" + System.nanoTime() % 1_000_000_000;
    Callable<Integer> attempt =
        () -> signUp(name, TestUser.PASSWORD).andReturn().getResponse().getStatus();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Integer> results =
          pool.invokeAll(List.of(attempt, attempt, attempt, attempt)).stream()
              .map(f -> f.resultNow())
              .toList();
      assertThat(results).containsOnlyOnce(201).filteredOn(s -> s == 409).hasSize(3);
    }
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM accounts a JOIN users u ON u.id = a.user_id WHERE u.username = ?")
                .param(name)
                .query(Long.class)
                .single())
        .isEqualTo(2);
  }

  @Test
  void logInWorksAndWrongDetailsAllLookTheSame() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    logIn(user.name, TestUser.PASSWORD).andExpect(status().isOk());
    String wrongPassword =
        logIn(user.name, "wrong password")
            .andExpect(status().isUnauthorized())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String unknownUser =
        logIn("nobody_here", "wrong password")
            .andExpect(status().isUnauthorized())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(wrongPassword).isEqualTo(unknownUser);
  }

  @Test
  void logInReplacesTheSessionId() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    Cookie before = user.session();
    Cookie after =
        mvc.perform(
                post("/api/v1/auth/login")
                    .cookie(before)
                    .with(Csrf.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(credentials(user.name, TestUser.PASSWORD)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getCookie("PM_SESSION");
    assertThat(after.getValue()).isNotEqualTo(before.getValue());
    mvc.perform(get("/api/v1/auth/me").cookie(before)).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/auth/me").cookie(after)).andExpect(status().isOk());
  }

  @Test
  void logOutEndsTheSessionOnTheServer() throws Exception {
    TestUser user = TestUser.signUp(mvc);
    user.post("/api/v1/auth/logout", "").andExpect(status().isNoContent());
    user.get("/api/v1/auth/me").andExpect(status().isUnauthorized());
  }

  @Test
  void writesNeedACsrfToken() throws Exception {
    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials("anyone", TestUser.PASSWORD)))
        .andExpect(status().isForbidden());
    // The cookie the browser gets, copied into the header, is accepted.
    Cookie token =
        mvc.perform(get("/api/v1/auth/csrf"))
            .andExpect(status().isNoContent())
            .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
            .andReturn()
            .getResponse()
            .getCookie("XSRF-TOKEN");
    mvc.perform(
            post("/api/v1/auth/login")
                .cookie(token)
                .header("X-XSRF-TOKEN", token.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials("anyone", TestUser.PASSWORD)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
  }

  @Test
  void theDatabaseItselfRefusesToRewriteTheLedger() throws Exception {
    TestUser.signUp(mvc);
    assertThatThrownBy(() -> jdbc.sql("UPDATE ledger_entries SET amount = 1").update())
        .hasMessageContaining("append-only");
    assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger_entries").update())
        .hasMessageContaining("append-only");
    assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET balance = -1").update())
        .hasMessageContaining("accounts_no_overdraft");
  }
}
