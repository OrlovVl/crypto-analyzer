package com.orlovvl.cryptoanalyzer.statistics.service;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.CorrelationMetric;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.math3.stat.correlation.PearsonsCorrelation;
import org.apache.commons.math3.stat.correlation.SpearmansCorrelation;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CorrelationService {

    private final StorageService storageService;

    public void calculateAndSaveCorrelations(List<Asset> assets) {
        log.info("Расчёт корреляций для {} активов", assets.size());

        for (int i = 0; i < assets.size(); i++) {
            for (int j = i + 1; j < assets.size(); j++) {
                Asset asset1 = assets.get(i);
                Asset asset2 = assets.get(j);
                calculateAndSaveCorrelation(asset1, asset2);
            }
        }
    }

    private void calculateAndSaveCorrelation(Asset asset1, Asset asset2) {
        List<Double> returns1 = getDailyReturns(asset1);
        List<Double> returns2 = getDailyReturns(asset2);

        if (returns1.size() < 2 || returns2.size() < 2) {
            log.warn("Недостаточно данных для корреляции между {} и {}", asset1.getSymbol(), asset2.getSymbol());
            return;
        }

        int size = Math.min(returns1.size(), returns2.size());
        double[] arr1 = returns1.stream().limit(size).mapToDouble(Double::doubleValue).toArray();
        double[] arr2 = returns2.stream().limit(size).mapToDouble(Double::doubleValue).toArray();

        double pearson;
        double spearman;
        try {
            PearsonsCorrelation pc = new PearsonsCorrelation();
            pearson = pc.correlation(arr1, arr2);
        } catch (Exception e) {
            log.warn("Ошибка при расчёте корреляции Пирсона: {}", e.getMessage());
            pearson = Double.NaN;
        }

        try {
            SpearmansCorrelation sc = new SpearmansCorrelation();
            spearman = sc.correlation(arr1, arr2);
        } catch (Exception e) {
            log.warn("Ошибка при расчёте корреляции Спирмена: {}", e.getMessage());
            spearman = Double.NaN;
        }

        CorrelationMetric metric = CorrelationMetric.builder()
                .asset1(asset1)
                .asset2(asset2)
                .pearsonCoef(Double.isNaN(pearson) ? null : pearson)
                .spearmanCoef(Double.isNaN(spearman) ? null : spearman)
                .calculatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        storageService.saveCorrelationMetrics(List.of(metric));
        log.info("Корреляция {} и {}: Пирсон={}, Спирмен={}",
                asset1.getSymbol(), asset2.getSymbol(),
                metric.getPearsonCoef(), metric.getSpearmanCoef());
    }

    private List<Double> getDailyReturns(Asset asset) {
        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) {
            return List.of();
        }

        LocalDateTime from = LocalDateTime.now(ZoneOffset.UTC).minusDays(30);
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneOffset.UTC));
        if (ohlcvList.size() < 2) return List.of();

        Map<LocalDateTime, List<Ohlcv>> byDay = ohlcvList.stream()
                .collect(Collectors.groupingBy(o -> o.getTimestamp().withHour(0).withMinute(0).withSecond(0)));

        List<LocalDateTime> sortedDays = byDay.keySet().stream().sorted().toList();
        if (sortedDays.size() < 2) return List.of();

        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < sortedDays.size(); i++) {
            List<Ohlcv> day1 = byDay.get(sortedDays.get(i - 1));
            List<Ohlcv> day2 = byDay.get(sortedDays.get(i));
            if (day1.isEmpty() || day2.isEmpty()) continue;
            Ohlcv last1 = day1.stream().max(Comparator.comparing(Ohlcv::getTimestamp)).orElse(null);
            Ohlcv last2 = day2.stream().max(Comparator.comparing(Ohlcv::getTimestamp)).orElse(null);
            if (last1.getClose().compareTo(BigDecimal.ZERO) == 0) continue;
            double ret = Math.log(last2.getClose().doubleValue() / last1.getClose().doubleValue());
            returns.add(ret);
        }

        if (returns.size() < 2) return List.of();
        return returns;
    }
}