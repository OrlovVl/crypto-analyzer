package com.orlovvl.cryptoanalyzer.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Сущность "Криптовалютный актив" (BTC, ETH и т.д.)
 */
@Entity
@Table(name = "assets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String symbol; // BTC, ETH

    @Column(nullable = false, length = 100)
    private String name;   // Bitcoin, Ethereum

    @Column(name = "added_date", nullable = false)
    private LocalDateTime addedDate;
}