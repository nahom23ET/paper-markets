package com.papermarkets;

import com.papermarkets.market.MarketSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class FakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock();
  }

  @Bean
  FakeExchange polymarket(MutableClock clock) {
    return new FakeExchange(MarketSource.POLYMARKET, clock);
  }

  @Bean
  FakeExchange kalshi(MutableClock clock) {
    return new FakeExchange(MarketSource.KALSHI, clock);
  }
}
