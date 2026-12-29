package com.papermarkets.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class ProxyFilterTest {

  private final MockHttpServletRequest request =
      new MockHttpServletRequest("GET", "/api/v1/markets");
  private final MockHttpServletResponse response = new MockHttpServletResponse();
  private final MockFilterChain chain = new MockFilterChain();

  private void filter(String secret) throws Exception {
    new ProxyFilter(secret, JsonMapper.builder().build()).doFilter(request, response, chain);
  }

  @Test
  void believesTheAddressWithoutASecretOnlyWhenTheHostGuaranteesIt() throws Exception {
    request.addHeader(ProxyFilter.ADDRESS_HEADER, "203.0.113.7");
    new ProxyFilter("", true, JsonMapper.builder().build()).doFilter(request, response, chain);
    assertThat(chain.getRequest().getRemoteAddr()).isEqualTo("203.0.113.7");
  }

  @Test
  void believesTheAddressOnlyWithTheRightSecret() throws Exception {
    request.addHeader(ProxyFilter.SECRET_HEADER, "s3cret");
    request.addHeader(ProxyFilter.ADDRESS_HEADER, "203.0.113.7");
    filter("s3cret");
    assertThat(chain.getRequest().getRemoteAddr()).isEqualTo("203.0.113.7");
  }

  @Test
  void refusesDirectCalls() throws Exception {
    request.addHeader(ProxyFilter.ADDRESS_HEADER, "203.0.113.7");
    filter("s3cret");
    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(chain.getRequest()).isNull();
  }

  @Test
  void refusesAWrongSecret() throws Exception {
    request.addHeader(ProxyFilter.SECRET_HEADER, "guess");
    filter("s3cret");
    assertThat(response.getStatus()).isEqualTo(403);
  }

  @Test
  void ignoresAddressHeadersWhenItIsOff() throws Exception {
    request.addHeader(ProxyFilter.ADDRESS_HEADER, "203.0.113.7");
    filter("");
    assertThat(chain.getRequest().getRemoteAddr()).isEqualTo("127.0.0.1");
  }

  @Test
  void healthChecksOfTheHostStayOpen() throws Exception {
    request.setRequestURI("/actuator/health/readiness");
    filter("s3cret");
    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(chain.getRequest()).isNotNull();
  }
}
