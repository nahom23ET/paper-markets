package com.papermarkets.account;

import com.papermarkets.common.ApiException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Credits of one user. Change it only while holding its row lock, through {@link LedgerService}.
 */
@Entity
@Table(name = "accounts")
public class Account {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long userId;

  @Enumerated(EnumType.STRING)
  private AccountKind kind;

  private BigDecimal balance = BigDecimal.ZERO;
  private BigDecimal reserved = BigDecimal.ZERO;

  protected Account() {}

  Account(long userId, AccountKind kind) {
    this.userId = userId;
    this.kind = kind;
  }

  void add(BigDecimal amount) {
    BigDecimal next = balance.add(amount);
    if (next.compareTo(reserved) < 0) {
      throw insufficient();
    }
    balance = next;
  }

  void reserve(BigDecimal amount) {
    if (available().compareTo(amount) < 0) {
      throw insufficient();
    }
    reserved = reserved.add(amount);
  }

  void release(BigDecimal amount) {
    if (reserved.compareTo(amount) < 0) {
      throw new IllegalStateException("Account " + id + " would release more than it reserved");
    }
    reserved = reserved.subtract(amount);
  }

  private static ApiException insufficient() {
    return ApiException.conflict(
        "INSUFFICIENT_CREDITS", "You do not have enough credits for this.");
  }

  public BigDecimal available() {
    return balance.subtract(reserved);
  }

  public Long getId() {
    return id;
  }

  public Long getUserId() {
    return userId;
  }

  public BigDecimal getBalance() {
    return balance;
  }

  public BigDecimal getReserved() {
    return reserved;
  }
}
