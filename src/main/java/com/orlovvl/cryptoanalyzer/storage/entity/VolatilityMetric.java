package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Метрика волатильности (дневная, недельная, месячная)
 */
@Entity
@Table(name = "volatility_metrics",
        uniqueConstraints = @UniqueConstraint(columnNames = {"asset_id", "period_type", "calculated_at"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VolatilityMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(name = "period_type", nullable = false, length = 10)
    private String periodType; // DAY, WEEK, MONTH

    @Column(nullable = false, precision = 10, scale = 6)
    private BigDecimal value; // в процентах

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;
}