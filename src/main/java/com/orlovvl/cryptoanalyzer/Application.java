package com.orlovvl.cryptoanalyzer;

import com.orlovvl.cryptoanalyzer.console.ConsoleMenu;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Exchange;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@SpringBootApplication
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class Application implements CommandLineRunner {

    private final StorageService storageService;
    private final ConsoleMenu consoleMenu;

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @Override
    public void run(String @NonNull ... args) {
        log.info("Инициализация базовых данных (биржи, активы, пары) при необходимости...");

        Exchange binance = storageService.findExchangeByName("Binance")
                .orElseGet(() -> {
                    Exchange ex = Exchange.builder()
                            .name("Binance")
                            .apiBaseUrl("https://api.binance.com")
                            .build();
                    return storageService.saveExchange(ex);
                });

        Asset btc = storageService.findAssetBySymbol("BTC")
                .orElseGet(() -> {
                    Asset a = Asset.builder()
                            .symbol("BTC")
                            .name("Bitcoin")
                            .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                            .build();
                    return storageService.saveAsset(a);
                });

        Asset eth = storageService.findAssetBySymbol("ETH")
                .orElseGet(() -> {
                    Asset a = Asset.builder()
                            .symbol("ETH")
                            .name("Ethereum")
                            .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                            .build();
                    return storageService.saveAsset(a);
                });

        Asset usdt = storageService.findAssetBySymbol("USDT")
                .orElseGet(() -> {
                    Asset a = Asset.builder()
                            .symbol("USDT")
                            .name("Tether USD")
                            .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                            .build();
                    return storageService.saveAsset(a);
                });

        createPairIfNotExists("BTCUSDT", btc, usdt, binance);
        createPairIfNotExists("ETHUSDT", eth, usdt, binance);

        log.info("Инициализация завершена. Запуск консольного меню...");
        consoleMenu.start();
    }

    private void createPairIfNotExists(String pairSymbol, Asset base, Asset quote, Exchange exchange) {
        if (storageService.findTradingPairBySymbol(pairSymbol).isEmpty()) {
            TradingPair pair = TradingPair.builder()
                    .pairSymbol(pairSymbol)
                    .baseAsset(base)
                    .quoteAsset(quote)
                    .exchange(exchange)
                    .build();
            storageService.saveTradingPair(pair);
            log.info("Создана торговая пара: {}", pairSymbol);
        }
    }
}