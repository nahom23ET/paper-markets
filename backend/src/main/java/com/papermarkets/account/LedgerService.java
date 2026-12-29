package com.papermarkets.account;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place where credits move. Every method needs a running transaction, and the caller gets
 * accounts from the lock methods here, so a balance is never changed without its row lock.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class LedgerService {

  public static final BigDecimal STARTING_CREDITS = new BigDecimal("10000.0000");

  private final AccountRepository accounts;
  private final LedgerEntryRepository entries;
  private final Clock clock;

  LedgerService(AccountRepository accounts, LedgerEntryRepository entries, Clock clock) {
    this.accounts = accounts;
    this.entries = entries;
    this.clock = clock;
  }

  public void openAccounts(long userId, Instant at) {
    for (AccountKind kind : AccountKind.values()) {
      Account account = accounts.save(new Account(userId, kind));
      post(account, LedgerType.SIGNUP_BONUS, STARTING_CREDITS, "signup", at);
    }
  }

  public Account lock(long userId, AccountKind kind) {
    return accounts
        .lock(userId, kind)
        .orElseThrow(() -> new IllegalStateException("User " + userId + " has no account"));
  }

  public Map<Long, Account> lockAll(Collection<Long> userIds, AccountKind kind) {
    return accounts.lockAll(userIds, kind).stream()
        .collect(Collectors.toMap(Account::getUserId, Function.identity()));
  }

  /** Adds a signed amount to a locked account and writes the matching ledger row. */
  public void post(Account account, LedgerType type, BigDecimal amount, String reference) {
    post(account, type, amount, reference, clock.instant());
  }

  /** For entries that belong to an earlier moment, which only demo accounts have. */
  public void post(
      Account account, LedgerType type, BigDecimal amount, String reference, Instant at) {
    if (amount.signum() == 0) {
      return;
    }
    account.add(amount);
    entries.save(new LedgerEntry(account, type, amount, reference, at));
  }

  /** Sets credits aside for an open order. They stay in the balance but cannot be spent twice. */
  public void reserve(Account account, BigDecimal amount) {
    account.reserve(amount);
  }

  public void release(Account account, BigDecimal amount) {
    account.release(amount);
  }
}
