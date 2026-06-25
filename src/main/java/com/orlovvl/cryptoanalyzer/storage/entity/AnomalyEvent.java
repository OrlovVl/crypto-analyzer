package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Событие аномалии
 */
@Entity
@Table(name = "anomaly_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnomalyEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(nullable = false)
    private LocalDateTime timestamp; // время аномального значения

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType; // PRICE_SPIKE, VOLUME_SPIKE, VOLATILITY_SPIKE

    @Column(nullable = false, length = 20)
    private String severity; // LOW, MEDIUM, HIGH

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;
}