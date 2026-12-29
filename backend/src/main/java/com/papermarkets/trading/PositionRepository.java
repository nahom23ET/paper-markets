package com.papermarkets.trading;

import com.papermarkets.market.Outcome;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PositionRepository extends JpaRepository<Position, Long> {

  Optional<Position> findByUserIdAndMarketIdAndOutcome(long userId, long marketId, Outcome outcome);
}
