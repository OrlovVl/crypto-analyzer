package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.VolatilityMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VolatilityMetricRepository extends JpaRepository<VolatilityMetric, Long> {
    List<VolatilityMetric> findByAssetOrderByCalculatedAtDesc(Asset asset);
}