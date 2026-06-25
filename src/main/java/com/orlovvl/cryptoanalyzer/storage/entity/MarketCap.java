package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Рыночная капитализация актива на момент времени
 */
@Entity
@Table(name = "market_cap",
        uniqueConstraints = @UniqueConstraint(columnNames = {"asset_id", "timestamp"}),
        indexes = {
                @Index(name = "idx_market_cap_asset_timestamp", columnList = "asset_id, timestamp")
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketCap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(nullable = false, precision = 20, scale = 2)
    private BigDecimal value; // в USD
}