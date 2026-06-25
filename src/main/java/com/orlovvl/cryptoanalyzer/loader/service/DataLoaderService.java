package com.orlovvl.cryptoanalyzer.loader.service;

import com.orlovvl.cryptoanalyzer.loader.client.BinanceClient;
import com.orlovvl.cryptoanalyzer.loader.client.CoinGeckoClient;
import com.orlovvl.cryptoanalyzer.loader.dto.BinanceKlineResponse;
import com.orlovvl.cryptoanalyzer.loader.dto.CoinGeckoSimplePriceResponse;
import com.orlovvl.cryptoanalyzer.loader.mapper.DataMapper;
import com.orlovvl.cryptoanalyzer.storage.entity.*;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataLoaderService {

    private final BinanceClient binanceClient;
    private final CoinGeckoClient coinGeckoClient;
    private final DataMapper dataMapper;
    private final StorageService storageService;

    @Value("${update.cooldown-seconds:60}")
    private int cooldownSeconds;

    private static final int HISTORY_DAYS = 32;
    private static final String COINGECKO_IDS = "bitcoin,ethereum";
    private static final String VS_CURRENCY = "usd";

    public void quickUpdate() {
        log.info("Запуск быстрого обновления...");

        Optional<LocalDateTime> lastUpdate = storageService.getLastUpdateTime();
        if (lastUpdate.isPresent()) {
            long secondsSince = java.time.Duration.between(lastUpdate.get(), LocalDateTime.now(ZoneOffset.UTC)).getSeconds();
            if (secondsSince < cooldownSeconds) {
                log.info("Данные уже актуальны (последнее обновление {} секунд назад). Следующее обновление не ранее чем через {} секунд.",
                        secondsSince, cooldownSeconds);
                return;
            }
        }

        doUpdate();
    }

    public void forceUpdate() {
        log.info("Принудительное обновление данных...");
        doUpdate();
    }

    private void doUpdate() {
        List<TradingPair> pairs = storageService.findAllAssets().stream()
                .filter(asset -> !"USDT".equals(asset.getSymbol()))
                .map(asset -> storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT"))
                .flatMap(Optional::stream)
                .toList();

        for (TradingPair pair : pairs) {
            loadNewKlinesForPair(pair);
        }

        updateMarketCapAndPrices();
        storageService.updateLastUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        log.info("Обновление завершено успешно.");
    }

    public void fullRestore() {
        log.info("Запуск полного восстановления пропусков за последние {} дней...", HISTORY_DAYS);

        List<TradingPair> pairs = storageService.findAllAssets().stream()
                .filter(asset -> !"USDT".equals(asset.getSymbol()))
                .map(asset -> storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT"))
                .flatMap(Optional::stream)
                .toList();

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime periodStart = now.minusDays(HISTORY_DAYS);
        LocalDateTime periodEnd = now.minusMinutes(15);

        for (TradingPair pair : pairs) {
            restoreHistoryForPair(pair, periodStart, periodEnd);
        }

        updateMarketCapAndPrices();
        storageService.updateLastUpdateTime(now);
        log.info("Полное восстановление за последние {} дней завершено.", HISTORY_DAYS);
    }

    private void loadNewKlinesForPair(TradingPair pair) {
        LocalDateTime from = storageService.getLastTimestampForPair(pair)
                .map(t -> t.plusNanos(1_000_000))
                .orElse(LocalDateTime.now(ZoneOffset.UTC).minusDays(HISTORY_DAYS));

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime to = now.minusMinutes(15);

        if (from.isAfter(to)) {
            log.info("Нет новых свечей для пары {}", pair.getPairSymbol());
            return;
        }

        log.info("Загрузка свечей для {} с {} по {}", pair.getPairSymbol(), from, to);

        long fromMillis = from.toInstant(ZoneOffset.UTC).toEpochMilli();
        long toMillis = to.toInstant(ZoneOffset.UTC).toEpochMilli();

        List<BinanceKlineResponse> klines = binanceClient.getKlines(pair.getPairSymbol(), fromMillis, toMillis);
        if (klines.isEmpty()) {
            log.info("Нет новых свечей для пары {}", pair.getPairSymbol());
            return;
        }

        List<Ohlcv> ohlcvList = klines.stream()
                .map(k -> dataMapper.toOhlcv(k, pair))
                .toList();

        storageService.saveOhlcv(ohlcvList);
        log.info("Загружено {} новых свечей для пары {}", ohlcvList.size(), pair.getPairSymbol());
    }

    private void restoreHistoryForPair(TradingPair pair, LocalDateTime periodStart, LocalDateTime periodEnd) {
        log.info("Восстановление истории для {} за период с {} по {}", pair.getPairSymbol(), periodStart, periodEnd);

        Optional<LocalDateTime> earliest = storageService.getEarliestTimestampForPair(pair);
        LocalDateTime start = periodStart;
        if (earliest.isPresent() && earliest.get().isAfter(periodStart)) {
            start = earliest.get();
        }

        if (start.isAfter(periodEnd)) {
            log.info("Для пары {} все данные за период уже загружены", pair.getPairSymbol());
            return;
        }

        long currentStartMillis = start.toInstant(ZoneOffset.UTC).toEpochMilli();
        long endMillis = periodEnd.toInstant(ZoneOffset.UTC).toEpochMilli();

        int totalLoaded = 0;
        while (currentStartMillis < endMillis) {
            List<BinanceKlineResponse> klines = binanceClient.getKlines(pair.getPairSymbol(), currentStartMillis, endMillis);
            if (klines.isEmpty()) break;

            List<Ohlcv> ohlcvList = klines.stream()
                    .map(k -> dataMapper.toOhlcv(k, pair))
                    .toList();

            storageService.saveOhlcv(ohlcvList);
            totalLoaded += ohlcvList.size();

            long lastOpenTime = klines.getLast().getOpenTime();
            currentStartMillis = lastOpenTime + 1;

            log.info("Загружено {} свечей для {}, всего загружено {}", ohlcvList.size(), pair.getPairSymbol(), totalLoaded);
        }

        log.info("Восстановление для {} завершено. Загружено {} свечей.", pair.getPairSymbol(), totalLoaded);
    }

    private void updateMarketCapAndPrices() {
        log.info("Обновление рыночной капитализации и цен через CoinGecko...");

        CoinGeckoSimplePriceResponse response = coinGeckoClient.getSimplePrice(COINGECKO_IDS, VS_CURRENCY);
        if (response == null || response.getData() == null || response.getData().isEmpty()) {
            log.warn("Не удалось получить данные от CoinGecko");
            return;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // Собираем карту assetId -> Asset
        Map<String, Asset> assetsMap = new HashMap<>();
        for (String coinId : COINGECKO_IDS.split(",")) {
            String symbol = coinId.equals("bitcoin") ? "BTC" : "ETH";
            Optional<Asset> assetOpt = storageService.findAssetBySymbol(symbol);
            assetOpt.ifPresent(asset -> assetsMap.put(coinId, asset));
        }

        List<MarketCap> caps = dataMapper.toMarketCapList(response, assetsMap, now);
        if (!caps.isEmpty()) {
            storageService.saveMarketCap(caps);
            log.info("Обновлена капитализация для {} активов", caps.size());
        } else {
            log.warn("Не удалось получить капитализацию для активов");
        }
    }
}