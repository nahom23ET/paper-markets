package com.papermarkets.account;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "ledger_entries")
class LedgerEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long accountId;

  @Enumerated(EnumType.STRING)
  private LedgerType type;

  private BigDecimal amount;
  private BigDecimal balanceAfter;
  private String reference;
  private Instant createdAt;

  protected LedgerEntry() {}

  LedgerEntry(Account account, LedgerType type, BigDecimal amount, String reference, Instant now) {
    this.accountId = account.getId();
    this.type = type;
    this.amount = amount;
    this.balanceAfter = account.getBalance();
    this.reference = reference;
    this.createdAt = now;
  }
}
