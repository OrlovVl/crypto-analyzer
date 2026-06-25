package com.orlovvl.cryptoanalyzer.util;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.experimental.UtilityClass;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@UtilityClass
public class CryptoUtils {

    public static TradingPair getPairOrWarn(StorageService storageService, Asset asset) {
        Optional<TradingPair> pairOpt = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT");
        return pairOpt.orElse(null);
    }

    public static List<Ohlcv> getOhlcvLastDays(StorageService storageService, TradingPair pair, int days) {
        return pair == null ? List.of() :
                storageService.getOhlcvForPairBetween(pair,
                        LocalDateTime.now(ZoneOffset.UTC).minusDays(days),
                        LocalDateTime.now(ZoneOffset.UTC));
    }
}