package com.orlovvl.cryptoanalyzer.analytics.service;

import com.orlovvl.cryptoanalyzer.forecasting.service.ForecastingService;
import com.orlovvl.cryptoanalyzer.statistics.service.AnomalyDetectionService;
import com.orlovvl.cryptoanalyzer.statistics.service.CorrelationService;
import com.orlovvl.cryptoanalyzer.statistics.service.VolatilityService;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsOrchestrator {

    private final StorageService storageService;
    private final BasicAnalyticsService basicAnalyticsService;
    private final VolatilityService volatilityService;
    private final CorrelationService correlationService;
    private final AnomalyDetectionService anomalyDetectionService;
    private final ForecastingService forecastingService;
    private final RankingService rankingService;

    @Transactional
    public void runAllAnalytics() {
        log.info("Запуск полного анализа...");
        List<Asset> allAssets = storageService.findAllAssets();
        List<Asset> assets = allAssets.stream()
                .filter(a -> !"USDT".equals(a.getSymbol()))
                .collect(Collectors.toList());

        if (assets.isEmpty()) {
            log.warn("Нет активов для анализа (кроме USDT)");
            return;
        }

        for (Asset asset : allAssets) {
            basicAnalyticsService.calculateBasicMetrics(asset);
        }

        for (Asset asset : allAssets) {
            volatilityService.calculateAndSaveVolatility(asset);
        }

        if (assets.size() >= 2) {
            correlationService.calculateAndSaveCorrelations(assets);
        } else {
            log.info("Для корреляции нужно минимум 2 актива (не считая USDT)");
        }

        for (Asset asset : assets) {
            anomalyDetectionService.detectAndSaveAnomalies(asset);
        }

        for (Asset asset : assets) {
            forecastingService.generateAndSaveForecasts(asset);
        }

        rankingService.printRankings();
        log.info("Рейтинги рассчитаны.");

        log.info("Полный анализ завершён.");
    }
}