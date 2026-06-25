package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;

import java.time.LocalDateTime;

@Entity
@Table(name = "correlation_metrics",
        uniqueConstraints = @UniqueConstraint(columnNames = {"asset1_id", "asset2_id", "calculated_at"}))
@Check(constraints = "asset1_id < asset2_id")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CorrelationMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset1_id", nullable = false)
    private Asset asset1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset2_id", nullable = false)
    private Asset asset2;

    @Column(name = "pearson_coef")
    private Double pearsonCoef;

    @Column(name = "spearman_coef")
    private Double spearmanCoef;

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;
}