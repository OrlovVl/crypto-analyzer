package com.orlovvl.cryptoanalyzer.storage.service;

import com.orlovvl.cryptoanalyzer.storage.entity.*;
import com.orlovvl.cryptoanalyzer.storage.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageService {

    private final AssetRepository assetRepository;
    private final ExchangeRepository exchangeRepository;
    private final TradingPairRepository tradingPairRepository;
    private final OhlcvRepository ohlcvRepository;
    private final MarketCapRepository marketCapRepository;
    private final VolatilityMetricRepository volatilityMetricRepository;
    private final CorrelationMetricRepository correlationMetricRepository;
    private final AnomalyEventRepository anomalyEventRepository;
    private final ForecastRepository forecastRepository;
    private final AppConfigRepository appConfigRepository;

    // === Работа с активами ===

    public Optional<Asset> findAssetBySymbol(String symbol) {
        return assetRepository.findBySymbol(symbol);
    }

    public Asset saveAsset(Asset asset) {
        return assetRepository.save(asset);
    }

    public List<Asset> findAllAssets() {
        return assetRepository.findAll();
    }

    // === Работа с биржами ===

    public Optional<Exchange> findExchangeByName(String name) {
        return exchangeRepository.findByName(name);
    }

    public Exchange saveExchange(Exchange exchange) {
        return exchangeRepository.save(exchange);
    }

    // === Работа с торговыми парами ===

    public Optional<TradingPair> findTradingPairBySymbol(String pairSymbol) {
        return tradingPairRepository.findByPairSymbol(pairSymbol);
    }

    public void saveTradingPair(TradingPair pair) {
        tradingPairRepository.save(pair);
    }

    // === Работа с OHLCV ===

    public boolean hasAnyOhlcvData() {
        return ohlcvRepository.count() > 0;
    }

    /**
     * Сохраняет свечи по одной, игнорируя дубликаты.
     * Каждая вставка выполняется в отдельной транзакции (через REQUIRES_NEW),
     * чтобы ошибка одной свечи не влияла на другие.
     * Внешняя транзакция отсутствует, чтобы не было rollback-only при ошибках.
     */
    public void saveOhlcv(List<Ohlcv> ohlcvList) {
        if (ohlcvList == null || ohlcvList.isEmpty()) return;

        int savedCount = 0;
        for (Ohlcv ohlcv : ohlcvList) {
            try {
                saveOhlcvSingle(ohlcv);
                savedCount++;
            } catch (DataIntegrityViolationException e) {
                log.debug("Дубликат OHLCV для {} в {}, пропущен",
                        ohlcv.getPair().getPairSymbol(), ohlcv.getTimestamp());
            } catch (Exception e) {
                log.warn("Ошибка сохранения OHLCV: {}", e.getMessage());
            }
        }
        if (savedCount > 0) {
            log.info("Сохранено {} новых записей OHLCV", savedCount);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveOhlcvSingle(Ohlcv ohlcv) {
        ohlcvRepository.save(ohlcv);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<LocalDateTime> getLastTimestampForPair(TradingPair pair) {
        return ohlcvRepository.findMaxTimestampByPair(pair);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<LocalDateTime> getEarliestTimestampForPair(TradingPair pair) {
        return ohlcvRepository.findMinTimestampByPair(pair);
    }

    public List<Ohlcv> getOhlcvForPairBetween(TradingPair pair, LocalDateTime from, LocalDateTime to) {
        return ohlcvRepository.findByPairAndTimestampBetween(pair, from, to);
    }

    // === Работа с рыночной капитализацией ===

    @Transactional
    public void saveMarketCap(List<MarketCap> marketCapList) {
        if (marketCapList == null || marketCapList.isEmpty()) return;
        try {
            marketCapRepository.saveAll(marketCapList);
            log.info("Сохранено {} записей капитализации", marketCapList.size());
        } catch (DataIntegrityViolationException e) {
            log.warn("Дубликаты капитализации пропущены");
        }
    }

    public List<MarketCap> getMarketCapForAsset(Asset asset, LocalDateTime from, LocalDateTime to) {
        return marketCapRepository.findByAssetAndTimestampBetweenOrderByTimestampAsc(asset, from, to);
    }

    // === Работа с метриками волатильности ===

    @Transactional
    public void saveVolatilityMetrics(List<VolatilityMetric> metrics) {
        if (metrics == null || metrics.isEmpty()) return;
        try {
            volatilityMetricRepository.saveAll(metrics);
            log.info("Сохранено {} метрик волатильности", metrics.size());
        } catch (DataIntegrityViolationException e) {
            log.warn("Дубликаты метрик волатильности пропущены");
        }
    }

    public List<VolatilityMetric> getVolatilityMetricsForAsset(Asset asset) {
        return volatilityMetricRepository.findByAssetOrderByCalculatedAtDesc(asset);
    }

    // === Работа с корреляциями ===

    @Transactional
    public void saveCorrelationMetrics(List<CorrelationMetric> metrics) {
        if (metrics == null || metrics.isEmpty()) return;
        try {
            correlationMetricRepository.saveAll(metrics);
            log.info("Сохранено {} метрик корреляции", metrics.size());
        } catch (DataIntegrityViolationException e) {
            log.warn("Дубликаты корреляций пропущены");
        }
    }

    public List<CorrelationMetric> getLatestCorrelations() {
        return correlationMetricRepository.findTopByOrderByCalculatedAtDesc();
    }

    // === Работа с аномалиями ===

    @Transactional
    public void saveAnomalies(List<AnomalyEvent> anomalies) {
        if (anomalies == null || anomalies.isEmpty()) return;
        anomalyEventRepository.saveAll(anomalies);
        log.info("Сохранено {} аномалий", anomalies.size());
    }

    public List<AnomalyEvent> getLastAnomalies() {
        return anomalyEventRepository.findTop10ByOrderByDetectedAtDesc();
    }

    // === Работа с прогнозами ===

    @Transactional
    public void saveForecasts(List<Forecast> forecasts) {
        if (forecasts == null || forecasts.isEmpty()) return;
        forecastRepository.saveAll(forecasts);
        log.info("Сохранено {} прогнозов", forecasts.size());
    }

    @Transactional(readOnly = true)
    public List<Forecast> getLatestForecasts() {
        return forecastRepository.findTop20ByOrderByCreatedAtDesc();
    }

    // === Работа с конфигурацией ===

    public Optional<String> getConfigValue(String key) {
        return appConfigRepository.findByKey(key).map(AppConfig::getValue);
    }

    @Transactional
    public void setConfigValue(String key, String value) {
        AppConfig config = appConfigRepository.findById(key)
                .orElse(AppConfig.builder().key(key).build());
        config.setValue(value);
        appConfigRepository.save(config);
    }

    @Transactional
    public void updateLastUpdateTime(LocalDateTime time) {
        setConfigValue("last_update_time", time.toString());
        log.info("Время последнего обновления установлено: {}", time);
    }

    public Optional<LocalDateTime> getLastUpdateTime() {
        return getConfigValue("last_update_time").map(LocalDateTime::parse);
    }
}