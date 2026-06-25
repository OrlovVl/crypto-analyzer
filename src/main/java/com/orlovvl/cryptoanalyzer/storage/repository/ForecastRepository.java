package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.Forecast;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ForecastRepository extends JpaRepository<Forecast, Long> {
    List<Forecast> findTop20ByOrderByCreatedAtDesc();
}