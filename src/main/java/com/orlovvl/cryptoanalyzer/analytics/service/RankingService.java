package com.orlovvl.cryptoanalyzer.analytics.service;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.MarketCap;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RankingService {

    private final StorageService storageService;

    public List<Asset> rankByMarketCap() {
        List<Asset> assets = storageService.findAllAssets().stream()
                .filter(a -> !"USDT".equals(a.getSymbol()))
                .collect(Collectors.toList());
        return assets.stream()
                .sorted((a1, a2) -> {
                    BigDecimal cap1 = getLatestMarketCap(a1);
                    BigDecimal cap2 = getLatestMarketCap(a2);
                    return cap2.compareTo(cap1);
                })
                .collect(Collectors.toList());
    }

    public List<Asset> rankByVolume() {
        List<Asset> assets = storageService.findAllAssets().stream()
                .filter(a -> !"USDT".equals(a.getSymbol()))
                .collect(Collectors.toList());
        return assets.stream()
                .sorted((a1, a2) -> {
                    double vol1 = getAverageDailyVolume(a1);
                    double vol2 = getAverageDailyVolume(a2);
                    return Double.compare(vol2, vol1);
                })
                .collect(Collectors.toList());
    }

    public List<Asset> rankByReturn() {
        List<Asset> assets = storageService.findAllAssets().stream()
                .filter(a -> !"USDT".equals(a.getSymbol()))
                .collect(Collectors.toList());
        return assets.stream()
                .sorted((a1, a2) -> {
                    double ret1 = getReturn(a1);
                    double ret2 = getReturn(a2);
                    return Double.compare(ret2, ret1);
                })
                .collect(Collectors.toList());
    }

    private BigDecimal getLatestMarketCap(Asset asset) {
        List<MarketCap> caps = storageService.getMarketCapForAsset(asset,
                LocalDateTime.now(ZoneOffset.UTC).minusDays(1),
                LocalDateTime.now(ZoneOffset.UTC));
        if (caps.isEmpty()) return BigDecimal.ZERO;
        return caps.getLast().getValue();
    }

    private double getAverageDailyVolume(Asset asset) {
        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) return 0.0;

        LocalDateTime from = LocalDateTime.now(ZoneOffset.UTC).minusDays(7);
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneOffset.UTC));
        if (ohlcvList.isEmpty()) return 0.0;

        Map<LocalDateTime, List<Ohlcv>> byDay = ohlcvList.stream()
                .collect(Collectors.groupingBy(o -> o.getTimestamp().toLocalDate().atStartOfDay()));

        List<Double> dailyVolumes = byDay.values().stream()
                .map(day -> day.stream().mapToDouble(o -> o.getVolume().doubleValue()).sum())
                .toList();

        if (dailyVolumes.isEmpty()) return 0.0;
        return dailyVolumes.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    private double getReturn(Asset asset) {
        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) return 0.0;
        LocalDateTime from = LocalDateTime.now(ZoneOffset.UTC).minusDays(7);
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneOffset.UTC));
        if (ohlcvList.size() < 2) return 0.0;
        BigDecimal first = ohlcvList.getFirst().getClose();
        BigDecimal last = ohlcvList.getLast().getClose();
        if (first.compareTo(BigDecimal.ZERO) == 0) return 0.0;
        return last.subtract(first).divide(first, 8, RoundingMode.HALF_UP).doubleValue();
    }

    public void printRankings() {
        List<Asset> byCap = rankByMarketCap();
        List<Asset> byVol = rankByVolume();
        List<Asset> byRet = rankByReturn();

        System.out.println("\n=== Рейтинги активов ===");

        System.out.println("\nПо рыночной капитализации (убывание):");
        for (int i = 0; i < byCap.size(); i++) {
            Asset a = byCap.get(i);
            System.out.printf("  %d. %s (%.2f USD)%n", i+1, a.getSymbol(), getLatestMarketCap(a));
        }

        System.out.println("\nПо среднему дневному объёму торгов за 7 дней (убывание):");
        for (int i = 0; i < byVol.size(); i++) {
            Asset a = byVol.get(i);
            System.out.printf("  %d. %s (%.2f)%n", i+1, a.getSymbol(), getAverageDailyVolume(a));
        }

        System.out.println("\nПо доходности за 7 дней (убывание):");
        for (int i = 0; i < byRet.size(); i++) {
            Asset a = byRet.get(i);
            double ret = getReturn(a);
            System.out.printf("  %d. %s (%.2f%%)%n", i+1, a.getSymbol(), ret * 100);
        }
        System.out.println();
    }

    public String getRankingsText() {
        StringBuilder sb = new StringBuilder();
        List<Asset> byCap = rankByMarketCap();
        List<Asset> byVol = rankByVolume();
        List<Asset> byRet = rankByReturn();

        sb.append("Market Cap (descending):\n");
        for (int i = 0; i < byCap.size(); i++) {
            Asset a = byCap.get(i);
            sb.append(String.format("  %d. %s (%.2f USD)%n", i+1, a.getSymbol(), getLatestMarketCap(a)));
        }
        sb.append("\nAverage Daily Volume (7 days):\n");
        for (int i = 0; i < byVol.size(); i++) {
            Asset a = byVol.get(i);
            sb.append(String.format("  %d. %s (%.2f)%n", i+1, a.getSymbol(), getAverageDailyVolume(a)));
        }
        sb.append("\n7-day Return (descending):\n");
        for (int i = 0; i < byRet.size(); i++) {
            Asset a = byRet.get(i);
            double ret = getReturn(a);
            sb.append(String.format("  %d. %s (%.2f%%)%n", i+1, a.getSymbol(), ret * 100));
        }
        return sb.toString();
    }
}