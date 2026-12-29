package com.papermarkets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ApplicationIT {

  @Autowired MockMvc mvc;

  @Test
  void healthIsPublicAndHidesDetails() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components").doesNotExist());
  }

  @Test
  void readinessAndExchangeHealthAreSeparate() throws Exception {
    mvc.perform(get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components").doesNotExist());
    mvc.perform(get("/actuator/health/exchanges")).andExpect(status().isOk());
    mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
  }

  @Test
  void everyResponseCarriesItsOwnRequestId() throws Exception {
    String sent = "from-the-client";
    mvc.perform(get("/api/v1/markets").header("X-Request-Id", sent))
        .andExpect(header().exists("X-Request-Id"))
        .andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.not(sent)));
  }

  @Test
  void openApiDocumentIsServed() throws Exception {
    mvc.perform(get("/api/v1/openapi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.openapi").exists());
  }

  @Test
  void unknownApiPathNeedsLoginAndReturnsAProblemDocument() throws Exception {
    mvc.perform(get("/api/v1/nope"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentType("application/problem+json"))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void securityHeadersAreSet() throws Exception {
    mvc.perform(get("/actuator/health").secure(true))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().exists("Content-Security-Policy"))
        .andExpect(header().exists("Strict-Transport-Security"));
  }

  @Test
  void onlyTheDocsPageMayRunItsOwnScripts() throws Exception {
    mvc.perform(get("/api/v1/swagger-ui/index.html"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    "Content-Security-Policy",
                    org.hamcrest.Matchers.startsWith("default-src 'self'; style-src")));
    mvc.perform(get("/api/v1/markets"))
        .andExpect(
            header()
                .string(
                    "Content-Security-Policy",
                    org.hamcrest.Matchers.startsWith("default-src 'none'")));
  }

  @Test
  void corsRejectsOtherOrigins() throws Exception {
    mvc.perform(get("/actuator/health").header("Origin", "https://evil.example"))
        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    mvc.perform(get("/api/v1/openapi").header("Origin", "https://evil.example"))
        .andExpect(status().isForbidden());
  }
}
