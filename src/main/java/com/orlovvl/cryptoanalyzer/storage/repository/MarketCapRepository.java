package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.MarketCap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface MarketCapRepository extends JpaRepository<MarketCap, Long> {
    List<MarketCap> findByAssetAndTimestampBetweenOrderByTimestampAsc(Asset asset, LocalDateTime from, LocalDateTime to);
}