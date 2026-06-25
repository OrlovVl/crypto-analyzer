package com.orlovvl.cryptoanalyzer.statistics;

import com.orlovvl.cryptoanalyzer.statistics.service.AnomalyDetectionService;
import com.orlovvl.cryptoanalyzer.storage.entity.AnomalyEvent;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование сервиса обнаружения аномалий (AnomalyDetectionService).
 */
@ExtendWith(MockitoExtension.class)
class AnomalyDetectionServiceTest {

    @Mock
    private StorageService storageService;

    private AnomalyDetectionService anomalyDetectionService;
    private Asset btcAsset;
    private TradingPair btcUsdtPair;

    @BeforeEach
    void setUp() {
        anomalyDetectionService = new AnomalyDetectionService(storageService);

        btcAsset = Asset.builder()
                .id(1L)
                .symbol("BTC")
                .name("Bitcoin")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        btcUsdtPair = TradingPair.builder()
                .id(1L)
                .pairSymbol("BTCUSDT")
                .baseAsset(btcAsset)
                .build();
    }

    /**
     * Тест: обнаружение аномалий в данных с явным выбросом.
     * Ожидаемый результат: аномалия обнаружена (цена 2000 сильно отличается от остальных).
     */
    @Test
    @DisplayName("detectAndSaveAnomalies: обнаружение ценового выброса")
    void testDetectPriceSpike() {
        // Подготовка данных: 30 свечей с нормальными ценами и один выброс
        List<Ohlcv> ohlcvList = createDataWithOutlier();

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        // Выполнение
        anomalyDetectionService.detectAndSaveAnomalies(btcAsset);

        // Проверка: аномалии сохранены
        ArgumentCaptor<List<AnomalyEvent>> captor = ArgumentCaptor.forClass(List.class);
        verify(storageService).saveAnomalies(captor.capture());

        List<AnomalyEvent> saved = captor.getValue();
        assertNotNull(saved);
        assertTrue(saved.size() > 0, "Должна быть обнаружена хотя бы одна аномалия");

        // Проверка: аномалия имеет тип PRICE_SPIKE
        boolean hasPriceSpike = saved.stream()
                .anyMatch(e -> "PRICE_SPIKE".equals(e.getEventType()));
        assertTrue(hasPriceSpike, "Должна быть обнаружена ценовая аномалия");
    }

    /**
     * Тест: обработка USDT (должен быть пропущен).
     * Ожидаемый результат: метод завершается без сохранения аномалий.
     */
    @Test
    @DisplayName("detectAndSaveAnomalies: USDT игнорируется")
    void testDetectAnomaliesSkipsUSDT() {
        Asset usdt = Asset.builder()
                .id(3L)
                .symbol("USDT")
                .name("Tether")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        anomalyDetectionService.detectAndSaveAnomalies(usdt);

        verify(storageService, never()).findTradingPairBySymbol(any());
        verify(storageService, never()).saveAnomalies(any());
    }

    /**
     * Тест: недостаточно данных для обнаружения аномалий.
     * Ожидаемый результат: метод завершается без сохранения аномалий.
     */
    @Test
    @DisplayName("detectAndSaveAnomalies: недостаточно данных (менее 20 свечей)")
    void testDetectAnomaliesInsufficientData() {
        // Подготовка данных: только 10 свечей
        List<Ohlcv> ohlcvList = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ohlcvList.add(createOhlcv(100 + i));
        }

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        anomalyDetectionService.detectAndSaveAnomalies(btcAsset);

        verify(storageService, never()).saveAnomalies(any());
    }

    /**
     * Тест: проверка агрегации аномалий (подтверждение минимум 2 методами).
     * Ожидаемый результат: аномалия сохраняется с отметкой о подтверждении.
     */
    @Test
    @DisplayName("detectAndSaveAnomalies: агрегация аномалий")
    void testAnomalyAggregation() {
        // Подготовка данных с явным выбросом, который будет обнаружен несколькими методами
        List<Ohlcv> ohlcvList = createDataWithStrongOutlier();

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        anomalyDetectionService.detectAndSaveAnomalies(btcAsset);

        ArgumentCaptor<List<AnomalyEvent>> captor = ArgumentCaptor.forClass(List.class);
        verify(storageService).saveAnomalies(captor.capture());

        List<AnomalyEvent> saved = captor.getValue();
        assertNotNull(saved);

        // Проверяем, что хотя бы одна аномалия содержит "confirmed by"
        boolean hasConfirmed = saved.stream()
                .anyMatch(e -> e.getDescription() != null && e.getDescription().contains("confirmed by"));
        assertTrue(hasConfirmed, "Аномалия должна быть подтверждена несколькими методами");
    }

    private Ohlcv createOhlcv(double price) {
        return Ohlcv.builder()
                .pair(btcUsdtPair)
                .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                .open(BigDecimal.valueOf(price))
                .high(BigDecimal.valueOf(price + 0.5))
                .low(BigDecimal.valueOf(price - 0.5))
                .close(BigDecimal.valueOf(price))
                .volume(BigDecimal.TEN)
                .build();
    }

    private List<Ohlcv> createDataWithOutlier() {
        List<Ohlcv> list = new ArrayList<>();
        // Нормальные цены: 95-105
        for (int i = 0; i < 30; i++) {
            double price = 100 + (Math.random() - 0.5) * 10;
            list.add(createOhlcv(price));
        }
        // Выброс: цена 2000 на 20-й позиции
        list.set(20, createOhlcv(2000));
        return list;
    }

    private List<Ohlcv> createDataWithStrongOutlier() {
        List<Ohlcv> list = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            double price = 100 + (Math.random() - 0.5) * 5;
            list.add(createOhlcv(price));
        }
        // Сильный выброс
        list.set(25, createOhlcv(5000));
        return list;
    }
}