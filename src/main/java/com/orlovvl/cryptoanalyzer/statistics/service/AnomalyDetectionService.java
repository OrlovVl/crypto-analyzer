package com.orlovvl.cryptoanalyzer.statistics.service;

import com.orlovvl.cryptoanalyzer.storage.entity.AnomalyEvent;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import com.orlovvl.cryptoanalyzer.util.CryptoUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnomalyDetectionService {

    private final StorageService storageService;

    private static final int WINDOW_SIZE = 20;
    private static final double ZSCORE_THRESHOLD = 3.0;
    private static final double SMA_THRESHOLD = 2.0;

    public void detectAndSaveAnomalies(Asset asset) {
        if ("USDT".equals(asset.getSymbol())) return; // игнорируем стейблкойн

        log.info("Обнаружение аномалий для {}", asset.getSymbol());

        TradingPair pair = CryptoUtils.getPairOrWarn(storageService, asset);
        if (pair == null) {
            log.warn("Торговая пара для {} не найдена", asset.getSymbol());
            return;
        }

        List<Ohlcv> ohlcvList = CryptoUtils.getOhlcvLastDays(storageService, pair, 7);
        if (ohlcvList.size() < WINDOW_SIZE) {
            log.warn("Недостаточно данных для обнаружения аномалий для {}", asset.getSymbol());
            return;
        }

        List<AnomalyEvent> anomalies = new ArrayList<>();

        List<Double> prices = ohlcvList.stream().map(o -> o.getClose().doubleValue()).collect(Collectors.toList());
        addAnomaliesByMethod(anomalies, asset, ohlcvList, detectByZScore(prices), "PRICE_SPIKE", "HIGH", "Z-score");

        List<Double> volumes = ohlcvList.stream().map(o -> o.getVolume().doubleValue()).collect(Collectors.toList());
        addAnomaliesByMethod(anomalies, asset, ohlcvList, detectByZScore(volumes), "VOLUME_SPIKE", "HIGH", "Z-score");

        addAnomaliesByMethod(anomalies, asset, ohlcvList, detectBySMA(prices), "PRICE_SPIKE", "MEDIUM", "SMA");

        addAnomaliesByMethod(anomalies, asset, ohlcvList, detectByIQR(prices), "PRICE_SPIKE", "MEDIUM", "IQR");

        List<AnomalyEvent> finalAnomalies = aggregateAnomalies(anomalies);

        if (!finalAnomalies.isEmpty()) {
            storageService.saveAnomalies(finalAnomalies);
            log.info("Обнаружено {} агрегированных аномалий для {}", finalAnomalies.size(), asset.getSymbol());
        } else {
            log.info("Аномалий не обнаружено для {}", asset.getSymbol());
        }
    }

    private void addAnomaliesByMethod(List<AnomalyEvent> anomalies, Asset asset, List<Ohlcv> ohlcvList,
                                      List<Integer> indices, String eventType, String severity, String methodName) {
        for (int idx : indices) {
            Ohlcv ohlcv = ohlcvList.get(idx);
            String description = methodName + "-anomaly: " + (eventType.contains("PRICE") ? ohlcv.getClose() : ohlcv.getVolume());
            AnomalyEvent event = AnomalyEvent.builder()
                    .asset(asset)
                    .timestamp(ohlcv.getTimestamp())
                    .eventType(eventType)
                    .severity(severity)
                    .description(description)
                    .detectedAt(LocalDateTime.now(ZoneOffset.UTC))
                    .build();
            anomalies.add(event);
        }
    }

    private List<AnomalyEvent> aggregateAnomalies(List<AnomalyEvent> anomalies) {
        Map<Integer, List<AnomalyEvent>> grouped = anomalies.stream()
                .collect(Collectors.groupingBy(e -> Objects.hash(e.getTimestamp(), e.getEventType())));

        List<AnomalyEvent> result = new ArrayList<>();
        for (List<AnomalyEvent> list : grouped.values()) {
            if (list.size() >= 2) {
                AnomalyEvent first = list.getFirst();
                first.setDescription(first.getDescription() + " (confirmed by " + list.size() + " methods)");
                result.add(first);
            }
        }
        return result;
    }

    private List<Integer> detectByZScore(List<Double> values) {
        if (values.size() < 2) return List.of();
        double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = values.stream().mapToDouble(v -> Math.pow(v - mean, 2)).sum() / (values.size() - 1);
        double std = Math.sqrt(variance);
        if (std == 0) return List.of();

        List<Integer> anomalies = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            double z = (values.get(i) - mean) / std;
            if (Math.abs(z) > ZSCORE_THRESHOLD) {
                anomalies.add(i);
            }
        }
        return anomalies;
    }

    private List<Integer> detectBySMA(List<Double> values) {
        if (values.size() < WINDOW_SIZE) return List.of();
        List<Integer> anomalies = new ArrayList<>();
        for (int i = WINDOW_SIZE; i < values.size(); i++) {
            List<Double> window = values.subList(i - WINDOW_SIZE, i);
            double mean = window.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double variance = window.stream().mapToDouble(v -> Math.pow(v - mean, 2)).sum() / (window.size() - 1);
            double std = Math.sqrt(variance);
            if (std == 0) continue;
            double diff = Math.abs(values.get(i) - mean);
            if (diff > SMA_THRESHOLD * std) {
                anomalies.add(i);
            }
        }
        return anomalies;
    }

    private List<Integer> detectByIQR(List<Double> values) {
        if (values.size() < 4) return List.of();
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);

        double q1 = quantile(sorted, 0.25);
        double q3 = quantile(sorted, 0.75);
        double iqr = q3 - q1;
        double lower = q1 - 1.5 * iqr;
        double upper = q3 + 1.5 * iqr;

        List<Integer> anomalies = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            double v = values.get(i);
            if (v < lower || v > upper) {
                anomalies.add(i);
            }
        }
        return anomalies;
    }

    private double quantile(List<Double> sorted, double p) {
        int n = sorted.size();
        double index = p * (n + 1);
        int k = (int) Math.floor(index);
        double d = index - k;
        if (k <= 0) return sorted.getFirst();
        if (k >= n) return sorted.getLast();
        return sorted.get(k - 1) + d * (sorted.get(k) - sorted.get(k - 1));
    }
}