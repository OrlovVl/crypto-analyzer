package com.orlovvl.cryptoanalyzer.storage.repository;

import com.orlovvl.cryptoanalyzer.storage.entity.AnomalyEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AnomalyEventRepository extends JpaRepository<AnomalyEvent, Long> {
    List<AnomalyEvent> findTop10ByOrderByDetectedAtDesc();
}