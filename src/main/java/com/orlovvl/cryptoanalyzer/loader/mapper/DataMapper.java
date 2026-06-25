package com.orlovvl.cryptoanalyzer.loader.mapper;

import com.orlovvl.cryptoanalyzer.loader.dto.BinanceKlineResponse;
import com.orlovvl.cryptoanalyzer.loader.dto.CoinGeckoSimplePriceResponse;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.MarketCap;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class DataMapper {

    public Ohlcv toOhlcv(BinanceKlineResponse kline, TradingPair pair) {
        if (kline == null || pair == null || kline.getOpenTime() == null) {
            throw new IllegalArgumentException("kline, pair и openTime не могут быть null");
        }

        LocalDateTime timestamp = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(kline.getOpenTime()), ZoneOffset.UTC
        );

        return Ohlcv.builder()
                .pair(pair)
                .timestamp(timestamp)
                .open(kline.getOpen() != null ? kline.getOpen() : BigDecimal.ZERO)
                .high(kline.getHigh() != null ? kline.getHigh() : BigDecimal.ZERO)
                .low(kline.getLow() != null ? kline.getLow() : BigDecimal.ZERO)
                .close(kline.getClose() != null ? kline.getClose() : BigDecimal.ZERO)
                .volume(kline.getVolume() != null ? kline.getVolume() : BigDecimal.ZERO)
                .build();
    }

    public MarketCap toMarketCap(Asset asset, BigDecimal marketCap, LocalDateTime timestamp) {
        if (asset == null || marketCap == null || timestamp == null) {
            throw new IllegalArgumentException("asset, marketCap и timestamp не могут быть null");
        }
        return MarketCap.builder()
                .asset(asset)
                .timestamp(timestamp)
                .value(marketCap)
                .build();
    }

    public List<MarketCap> toMarketCapList(CoinGeckoSimplePriceResponse response,
                                           Map<String, Asset> assetsMap,
                                           LocalDateTime timestamp) {
        List<MarketCap> caps = new ArrayList<>();
        if (response == null || response.getData() == null || response.getData().isEmpty()) {
            return caps;
        }

        for (Map.Entry<String, Map<String, Object>> entry : response.getData().entrySet()) {
            String assetId = entry.getKey();
            Map<String, Object> values = entry.getValue();
            Asset asset = assetsMap.get(assetId);
            if (asset == null) continue;

            Object capObj = values.get("usd_market_cap");
            if (capObj == null) continue;

            BigDecimal cap = toBigDecimal(capObj);
            if (cap != null) {
                caps.add(toMarketCap(asset, cap, timestamp));
            }
        }
        return caps;
    }

    private BigDecimal toBigDecimal(Object value) {
        switch (value) {
            case null -> {
                return null;
            }
            case BigDecimal bigDecimal -> {
                return bigDecimal;
            }
            case Number number -> {
                return BigDecimal.valueOf(number.doubleValue());
            }
            default -> {
            }
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}