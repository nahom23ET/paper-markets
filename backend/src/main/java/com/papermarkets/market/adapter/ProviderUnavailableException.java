package com.papermarkets.market.adapter;

import com.papermarkets.market.MarketSource;

public class ProviderUnavailableException extends RuntimeException {

  public ProviderUnavailableException(MarketSource source, Throwable cause) {
    super(source + " did not answer", cause);
  }
}
