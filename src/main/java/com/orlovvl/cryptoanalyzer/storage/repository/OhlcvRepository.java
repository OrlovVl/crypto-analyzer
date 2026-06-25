package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OhlcvRepository extends JpaRepository<Ohlcv, Long> {

    @Query("SELECT o FROM Ohlcv o WHERE o.pair = :pair AND o.timestamp >= :from AND o.timestamp <= :to ORDER BY o.timestamp ASC")
    List<Ohlcv> findByPairAndTimestampBetween(@Param("pair") TradingPair pair,
                                              @Param("from") LocalDateTime from,
                                              @Param("to") LocalDateTime to);

    @Transactional(readOnly = true)
    @Query("SELECT MAX(o.timestamp) FROM Ohlcv o WHERE o.pair = :pair")
    Optional<LocalDateTime> findMaxTimestampByPair(@Param("pair") TradingPair pair);

    @Transactional(readOnly = true)
    @Query("SELECT MIN(o.timestamp) FROM Ohlcv o WHERE o.pair = :pair")
    Optional<LocalDateTime> findMinTimestampByPair(@Param("pair") TradingPair pair);
}