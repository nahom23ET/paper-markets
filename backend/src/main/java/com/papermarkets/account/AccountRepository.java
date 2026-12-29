package com.papermarkets.account;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, Long> {

  Optional<Account> findByUserIdAndKind(long userId, AccountKind kind);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Account a where a.userId = :userId and a.kind = :kind")
  Optional<Account> lock(long userId, AccountKind kind);

  /** Always in id order, so two transactions that need the same accounts cannot deadlock. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Account a where a.userId in :userIds and a.kind = :kind order by a.id")
  List<Account> lockAll(Collection<Long> userIds, AccountKind kind);
}
