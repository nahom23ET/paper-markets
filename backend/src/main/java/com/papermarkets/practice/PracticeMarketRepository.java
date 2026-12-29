package com.papermarkets.practice;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PracticeMarketRepository extends JpaRepository<PracticeMarket, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select m from PracticeMarket m where m.id = :id")
  Optional<PracticeMarket> lock(long id);

  @Query(
      """
      select p.id from PracticeMarket p join Market m on m.id = p.marketId
      where p.status = com.papermarkets.practice.PracticeMarket.Status.OPEN
        and m.status = com.papermarkets.market.MarketStatus.RESOLVED
      order by p.id
      """)
  List<Long> findToSettle();
}
