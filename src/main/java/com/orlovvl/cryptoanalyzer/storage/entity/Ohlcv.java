package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Сущность "Свеча OHLCV" (Open, High, Low, Close, Volume)
 */
@Entity
@Table(name = "ohlcv",
        uniqueConstraints = @UniqueConstraint(columnNames = {"pair_id", "timestamp"}),
        indexes = {
                @Index(name = "idx_ohlcv_pair_timestamp", columnList = "pair_id, timestamp")
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Ohlcv {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pair_id", nullable = false)
    private TradingPair pair;

    @Column(nullable = false)
    private LocalDateTime timestamp; // Время начала свечи (UTC)

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal open;

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal high;

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal low;

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal close;

    @Column(nullable = false, precision = 20, scale = 8)
    private BigDecimal volume;
}