package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.CorrelationMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CorrelationMetricRepository extends JpaRepository<CorrelationMetric, Long> {
    List<CorrelationMetric> findTopByOrderByCalculatedAtDesc();
}