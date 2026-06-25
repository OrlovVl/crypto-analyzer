package com.orlovvl.cryptoanalyzer.statistics.service;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.entity.VolatilityMetric;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class VolatilityService {

    private final StorageService storageService;

    private static final int DAY_PERIODS = 96;
    private static final int WEEK_PERIODS = 672;
    private static final int MONTH_PERIODS = 2880;

    public void calculateAndSaveVolatility(Asset asset) {
        log.info("Расчёт волатильности для {}", asset.getSymbol());

        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) {
            log.warn("Торговая пара для {} не найдена", asset.getSymbol());
            return;
        }

        LocalDateTime from = LocalDateTime.now(ZoneOffset.UTC).minusDays(30);
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneOffset.UTC));
        if (ohlcvList.size() < 2) {
            log.warn("Недостаточно данных для расчёта волатильности для {}", asset.getSymbol());
            return;
        }

        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < ohlcvList.size(); i++) {
            BigDecimal prevClose = ohlcvList.get(i - 1).getClose();
            BigDecimal currClose = ohlcvList.get(i).getClose();
            if (prevClose.compareTo(BigDecimal.ZERO) == 0) continue;
            double ret = Math.log(currClose.doubleValue() / prevClose.doubleValue());
            returns.add(ret);
        }

        if (returns.isEmpty()) {
            log.warn("Не удалось вычислить доходности для {}", asset.getSymbol());
            return;
        }

        double sigma15m = 0.0;
        if (returns.size() > 1) {
            double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double variance = returns.stream().mapToDouble(r -> Math.pow(r - mean, 2)).sum() / (returns.size() - 1);
            sigma15m = Math.sqrt(variance);
        } else {
            log.warn("Только одна доходность для {}, волатильность установлена в 0", asset.getSymbol());
        }

        double sigmaDay = sigma15m * Math.sqrt(DAY_PERIODS);
        double sigmaWeek = sigma15m * Math.sqrt(WEEK_PERIODS);
        double sigmaMonth = sigma15m * Math.sqrt(MONTH_PERIODS);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        List<VolatilityMetric> metrics = new ArrayList<>();
        metrics.add(VolatilityMetric.builder()
                .asset(asset)
                .periodType("DAY")
                .value(BigDecimal.valueOf(sigmaDay * 100).setScale(6, RoundingMode.HALF_UP))
                .calculatedAt(now)
                .build());
        metrics.add(VolatilityMetric.builder()
                .asset(asset)
                .periodType("WEEK")
                .value(BigDecimal.valueOf(sigmaWeek * 100).setScale(6, RoundingMode.HALF_UP))
                .calculatedAt(now)
                .build());
        metrics.add(VolatilityMetric.builder()
                .asset(asset)
                .periodType("MONTH")
                .value(BigDecimal.valueOf(sigmaMonth * 100).setScale(6, RoundingMode.HALF_UP))
                .calculatedAt(now)
                .build());

        storageService.saveVolatilityMetrics(metrics);
        log.info("Волатильность для {}: дневная={}%, недельная={}%, месячная={}%",
                asset.getSymbol(),
                metrics.get(0).getValue(),
                metrics.get(1).getValue(),
                metrics.get(2).getValue());
    }
}