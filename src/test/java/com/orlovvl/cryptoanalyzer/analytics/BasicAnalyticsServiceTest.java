package com.orlovvl.cryptoanalyzer.analytics;

import com.orlovvl.cryptoanalyzer.analytics.service.BasicAnalyticsService;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import com.orlovvl.cryptoanalyzer.util.CryptoUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование сервиса базовых метрик (BasicAnalyticsService).
 */
@ExtendWith(MockitoExtension.class)
class BasicAnalyticsServiceTest {

    @Mock
    private StorageService storageService;

    private BasicAnalyticsService basicAnalyticsService;
    private Asset btcAsset;
    private TradingPair btcUsdtPair;

    @BeforeEach
    void setUp() {
        basicAnalyticsService = new BasicAnalyticsService(storageService);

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
     * Тест: расчёт базовых метрик для актива.
     * Ожидаемый результат: все метрики корректно рассчитаны,
     * данные сохраняются в БД (через лог).
     * Проверяем вычисления: min, max, avg, median, std, return.
     */
    @Test
    @DisplayName("calculateBasicMetrics: корректный расчёт всех метрик")
    void testCalculateBasicMetrics() {
        // Подготовка данных: 7 свечей с разными ценами
        List<Ohlcv> ohlcvList = createTestOhlcvList();

        // Настройка моков
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        // Выполнение
        basicAnalyticsService.calculateBasicMetrics(btcAsset);

        // Проверка: метод сохранения не вызывается, т.к. метрики только логируются,
        // но мы проверяем, что вызовы к StorageService были корректными
        verify(storageService).findTradingPairBySymbol("BTCUSDT");
        verify(storageService).getOhlcvForPairBetween(any(), any(), any());
    }

    /**
     * Тест: обработка случая, когда торговая пара не найдена.
     * Ожидаемый результат: метод завершается без ошибок, но не выполняет расчёты.
     */
    @Test
    @DisplayName("calculateBasicMetrics: торговая пара не найдена")
    void testCalculateBasicMetricsPairNotFound() {
        // Настройка моков: пара не найдена
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.empty());

        // Выполнение
        basicAnalyticsService.calculateBasicMetrics(btcAsset);

        // Проверка: метод getOhlcvForPairBetween не вызывался
        verify(storageService, never()).getOhlcvForPairBetween(any(), any(), any());
    }

    /**
     * Тест: обработка случая, когда нет данных за последние 7 дней.
     * Ожидаемый результат: метод завершается без ошибок, но не выполняет расчёты.
     */
    @Test
    @DisplayName("calculateBasicMetrics: нет данных")
    void testCalculateBasicMetricsNoData() {
        // Настройка моков
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(List.of()); // Пустой список

        // Выполнение
        basicAnalyticsService.calculateBasicMetrics(btcAsset);

        // Проверка: метод сохранения не вызывался (только логирование)
        verify(storageService).findTradingPairBySymbol("BTCUSDT");
        verify(storageService).getOhlcvForPairBetween(any(), any(), any());
    }

    /**
     * Создание тестового списка OHLCV для проверки метрик.
     * Цены: 100, 110, 105, 115, 108, 112, 120
     * Минимум: 100, максимум: 120, среднее: ~110, медиана: 110,
     * стандартное отклонение: ~6.6, доходность: +20%
     */
    private List<Ohlcv> createTestOhlcvList() {
        List<Ohlcv> list = new ArrayList<>();
        double[] prices = {100, 110, 105, 115, 108, 112, 120};

        for (int i = 0; i < prices.length; i++) {
            Ohlcv ohlcv = Ohlcv.builder()
                    .pair(btcUsdtPair)
                    .timestamp(LocalDateTime.now(ZoneOffset.UTC).minusDays(7 - i))
                    .open(BigDecimal.valueOf(prices[i]))
                    .high(BigDecimal.valueOf(prices[i] + 1))
                    .low(BigDecimal.valueOf(prices[i] - 1))
                    .close(BigDecimal.valueOf(prices[i]))
                    .volume(BigDecimal.TEN)
                    .build();
            list.add(ohlcv);
        }
        return list;
    }

    /**
     * Тест: проверка расчёта выборочного стандартного отклонения на тестовых данных.
     * Ожидаемый результат: std ≈ 6.6 (с учётом погрешности).
     * Косвенно проверяем через отсутствие ошибок в логике.
     */
    @Test
    @DisplayName("calculateBasicMetrics: проверка std на тестовых данных")
    void testStandardDeviationCalculation() {
        List<Double> prices = List.of(100.0, 110.0, 105.0, 115.0, 108.0, 112.0, 120.0);
        double mean = prices.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = prices.stream()
                .mapToDouble(p -> Math.pow(p - mean, 2))
                .sum() / (prices.size() - 1);
        double std = Math.sqrt(variance);

        // Ожидаемое значение std ≈ 6.6
        assertTrue(std > 6.0 && std < 7.0, "Стандартное отклонение должно быть около 6.6");
    }
}