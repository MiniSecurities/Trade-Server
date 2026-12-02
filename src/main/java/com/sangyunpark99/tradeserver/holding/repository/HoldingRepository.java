package com.sangyunpark99.tradeserver.holding.repository;

import com.sangyunpark99.tradeserver.holding.entity.Holding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, Long> {

    Optional<Holding> findByAccountIdAndSymbol(long accountId, String symbol);
}
