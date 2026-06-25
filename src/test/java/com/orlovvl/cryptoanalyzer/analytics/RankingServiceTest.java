package com.orlovvl.cryptoanalyzer.analytics;

import com.orlovvl.cryptoanalyzer.analytics.service.RankingService;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.MarketCap;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование сервиса рейтингов (RankingService).
 */
@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    @Mock
    private StorageService storageService;

    private RankingService rankingService;
    private Asset btcAsset;
    private Asset ethAsset;
    private TradingPair btcUsdtPair;
    private TradingPair ethUsdtPair;

    @BeforeEach
    void setUp() {
        rankingService = new RankingService(storageService);

        btcAsset = Asset.builder()
                .id(1L)
                .symbol("BTC")
                .name("Bitcoin")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        ethAsset = Asset.builder()
                .id(2L)
                .symbol("ETH")
                .name("Ethereum")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        btcUsdtPair = TradingPair.builder()
                .id(1L)
                .pairSymbol("BTCUSDT")
                .build();

        ethUsdtPair = TradingPair.builder()
                .id(2L)
                .pairSymbol("ETHUSDT")
                .build();
    }

    /**
     * Тест: рейтинг по рыночной капитализации.
     * Ожидаемый результат: активы отсортированы по убыванию капитализации (BTC > ETH).
     */
    @Test
    @DisplayName("rankByMarketCap: корректная сортировка по капитализации")
    void testRankByMarketCap() {
        when(storageService.findAllAssets())
                .thenReturn(List.of(btcAsset, ethAsset));

        when(storageService.getMarketCapForAsset(eq(btcAsset), any(), any()))
                .thenReturn(List.of(MarketCap.builder()
                        .asset(btcAsset)
                        .value(new BigDecimal("1000000000000"))
                        .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                        .build()));

        when(storageService.getMarketCapForAsset(eq(ethAsset), any(), any()))
                .thenReturn(List.of(MarketCap.builder()
                        .asset(ethAsset)
                        .value(new BigDecimal("200000000000"))
                        .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                        .build()));

        List<Asset> ranked = rankingService.rankByMarketCap();

        assertEquals(2, ranked.size());
        assertEquals("BTC", ranked.get(0).getSymbol());
        assertEquals("ETH", ranked.get(1).getSymbol());
    }

    /**
     * Тест: рейтинг по среднему дневному объёму.
     * Ожидаемый результат: активы отсортированы по убыванию объёма.
     */
    @Test
    @DisplayName("rankByVolume: корректная сортировка по объёму")
    void testRankByVolume() {
        when(storageService.findAllAssets())
                .thenReturn(List.of(btcAsset, ethAsset));
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.findTradingPairBySymbol("ETHUSDT"))
                .thenReturn(Optional.of(ethUsdtPair));

        when(storageService.getOhlcvForPairBetween(eq(btcUsdtPair), any(), any()))
                .thenReturn(createVolumeData(100.0));
        when(storageService.getOhlcvForPairBetween(eq(ethUsdtPair), any(), any()))
                .thenReturn(createVolumeData(1000.0));

        List<Asset> ranked = rankingService.rankByVolume();

        assertNotNull(ranked);
        assertEquals(2, ranked.size());
        assertEquals("ETH", ranked.get(0).getSymbol());
        assertEquals("BTC", ranked.get(1).getSymbol());
    }

    /**
     * Тест: рейтинг по доходности.
     * Ожидаемый результат: активы отсортированы по убыванию доходности.
     */
    @Test
    @DisplayName("rankByReturn: корректная сортировка по доходности")
    void testRankByReturn() {
        when(storageService.findAllAssets())
                .thenReturn(List.of(btcAsset, ethAsset));
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.findTradingPairBySymbol("ETHUSDT"))
                .thenReturn(Optional.of(ethUsdtPair));

        when(storageService.getOhlcvForPairBetween(eq(btcUsdtPair), any(), any()))
                .thenReturn(createReturnData(100.0, 110.0));
        when(storageService.getOhlcvForPairBetween(eq(ethUsdtPair), any(), any()))
                .thenReturn(createReturnData(100.0, 105.0));

        List<Asset> ranked = rankingService.rankByReturn();

        assertNotNull(ranked);
        assertEquals(2, ranked.size());
        assertEquals("BTC", ranked.get(0).getSymbol());
        assertEquals("ETH", ranked.get(1).getSymbol());
    }

    /**
     * Тест: getRankingsText возвращает текст в правильном формате.
     * Ожидаемый результат: текст содержит все три категории рейтингов.
     */
    @Test
    @DisplayName("getRankingsText: корректное формирование текста рейтингов")
    void testGetRankingsText() {
        when(storageService.findAllAssets())
                .thenReturn(List.of(btcAsset, ethAsset));

        when(storageService.getMarketCapForAsset(eq(btcAsset), any(), any()))
                .thenReturn(List.of(MarketCap.builder()
                        .asset(btcAsset)
                        .value(new BigDecimal("1000000000000"))
                        .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                        .build()));
        when(storageService.getMarketCapForAsset(eq(ethAsset), any(), any()))
                .thenReturn(List.of(MarketCap.builder()
                        .asset(ethAsset)
                        .value(new BigDecimal("200000000000"))
                        .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                        .build()));

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.findTradingPairBySymbol("ETHUSDT"))
                .thenReturn(Optional.of(ethUsdtPair));

        // Используем разные данные для каждого вызова getOhlcvForPairBetween
        // BTC объём = 100, ETH объём = 200
        when(storageService.getOhlcvForPairBetween(eq(btcUsdtPair), any(), any()))
                .thenReturn(createVolumeAndReturnData(100.0, 110.0));
        when(storageService.getOhlcvForPairBetween(eq(ethUsdtPair), any(), any()))
                .thenReturn(createVolumeAndReturnData(200.0, 105.0));

        String text = rankingService.getRankingsText();

        assertNotNull(text);
        assertTrue(text.contains("Market Cap"));
        assertTrue(text.contains("Average Daily Volume"));
        assertTrue(text.contains("7-day Return"));
        assertTrue(text.contains("BTC"));
        assertTrue(text.contains("ETH"));
    }

    /**
     * Создание данных с объёмом и доходностью.
     */
    private List<Ohlcv> createVolumeAndReturnData(double volume, double lastPrice) {
        List<Ohlcv> list = new ArrayList<>();
        double firstPrice = 100.0;
        for (int i = 0; i < 10; i++) {
            double price = firstPrice + (lastPrice - firstPrice) * i / 9.0;
            list.add(Ohlcv.builder()
                    .close(BigDecimal.valueOf(price))
                    .volume(BigDecimal.valueOf(volume))
                    .timestamp(LocalDateTime.now(ZoneOffset.UTC).minusDays(10 - i))
                    .build());
        }
        return list;
    }

    private List<Ohlcv> createReturnData(double firstPrice, double lastPrice) {
        List<Ohlcv> list = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            double price = firstPrice + (lastPrice - firstPrice) * i / 9.0;
            list.add(Ohlcv.builder()
                    .close(BigDecimal.valueOf(price))
                    .volume(BigDecimal.TEN)
                    .timestamp(LocalDateTime.now(ZoneOffset.UTC).minusDays(10 - i))
                    .build());
        }
        return list;
    }

    private List<Ohlcv> createVolumeData(double volume) {
        List<Ohlcv> list = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            list.add(Ohlcv.builder()
                    .close(BigDecimal.valueOf(100 + i))
                    .volume(BigDecimal.valueOf(volume))
                    .timestamp(LocalDateTime.now(ZoneOffset.UTC).minusDays(10 - i))
                    .build());
        }
        return list;
    }
}