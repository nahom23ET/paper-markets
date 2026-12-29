package com.papermarkets.market;

public enum Outcome {
  YES,
  NO;

  public Outcome opposite() {
    return this == YES ? NO : YES;
  }
}
