package com.orlovvl.cryptoanalyzer.analytics.service;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import com.orlovvl.cryptoanalyzer.util.CryptoUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BasicAnalyticsService {

    private final StorageService storageService;

    public void calculateBasicMetrics(Asset asset) {
        log.info("Расчёт базовых метрик для {}", asset.getSymbol());

        TradingPair pair = CryptoUtils.getPairOrWarn(storageService, asset);
        if (pair == null) {
            log.warn("Торговая пара для {} не найдена", asset.getSymbol());
            return;
        }

        List<Ohlcv> ohlcvList = CryptoUtils.getOhlcvLastDays(storageService, pair, 7);
        if (ohlcvList.isEmpty()) {
            log.warn("Нет данных для {} за последние 7 дней", asset.getSymbol());
            return;
        }

        List<BigDecimal> closes = ohlcvList.stream().map(Ohlcv::getClose).toList();
        List<BigDecimal> volumes = ohlcvList.stream().map(Ohlcv::getVolume).toList();

        BigDecimal min = Collections.min(closes);
        BigDecimal max = Collections.max(closes);

        BigDecimal avg = closes.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(closes.size()), 8, RoundingMode.HALF_UP);

        List<BigDecimal> sorted = closes.stream().sorted().toList();
        BigDecimal median;
        int size = sorted.size();
        if (size % 2 == 0) {
            median = sorted.get(size / 2 - 1).add(sorted.get(size / 2)).divide(BigDecimal.valueOf(2), 8, RoundingMode.HALF_UP);
        } else {
            median = sorted.get(size / 2);
        }

        double std = 0.0;
        if (closes.size() > 1) {
            double variance = closes.stream()
                    .mapToDouble(c -> c.subtract(avg).doubleValue())
                    .map(d -> d * d)
                    .sum() / (closes.size() - 1);
            std = Math.sqrt(variance);
        }

        BigDecimal firstPrice = closes.getFirst();
        BigDecimal lastPrice = closes.getLast();

        BigDecimal returnRate = BigDecimal.ZERO;
        if (firstPrice.compareTo(BigDecimal.ZERO) != 0) {
            returnRate = lastPrice.subtract(firstPrice).divide(firstPrice, 8, RoundingMode.HALF_UP);
        } else {
            log.warn("Первая цена для {} равна нулю, доходность не вычислена", asset.getSymbol());
        }

        BigDecimal firstVolume = volumes.getFirst();
        BigDecimal lastVolume = volumes.getLast();
        BigDecimal volumeChange = BigDecimal.ZERO;
        if (firstVolume.compareTo(BigDecimal.ZERO) != 0) {
            volumeChange = lastVolume.subtract(firstVolume).divide(firstVolume, 8, RoundingMode.HALF_UP);
        }

        log.info("Метрики для {}: min={}, max={}, avg={}, median={}, std={}, доходность={}, изменение объёма={}",
                asset.getSymbol(), min, max, avg, median, std, returnRate, volumeChange);
    }
}