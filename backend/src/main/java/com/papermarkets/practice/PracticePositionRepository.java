package com.papermarkets.practice;

import com.papermarkets.market.Outcome;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface PracticePositionRepository extends JpaRepository<PracticePosition, Long> {

  Optional<PracticePosition> findByUserIdAndPracticeMarketIdAndOutcome(
      long userId, long practiceMarketId, Outcome outcome);

  List<PracticePosition> findByPracticeMarketIdAndQuantityGreaterThan(
      long practiceMarketId, BigDecimal quantity);
}
