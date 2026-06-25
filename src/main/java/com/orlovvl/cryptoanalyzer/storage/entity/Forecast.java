package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Прогноз цены и объёма для актива
 */
@Entity
@Table(name = "forecasts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Forecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(name = "forecast_timestamp", nullable = false)
    private LocalDateTime forecastTimestamp; // момент, на который сделан прогноз

    @Column(name = "price_forecast", precision = 20, scale = 8)
    private BigDecimal priceForecast;

    @Column(name = "volume_forecast", precision = 20, scale = 8)
    private BigDecimal volumeForecast;

    @Column(name = "model_type", nullable = false, length = 20)
    private String modelType; // LINEAR_REGRESSION, SMA, EMA

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}