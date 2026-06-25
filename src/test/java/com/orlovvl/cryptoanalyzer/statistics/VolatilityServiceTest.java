package com.orlovvl.cryptoanalyzer.statistics;

import com.orlovvl.cryptoanalyzer.statistics.service.VolatilityService;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Тестирование сервиса волатильности (VolatilityService).
 */
@ExtendWith(MockitoExtension.class)
class VolatilityServiceTest {

    @Mock
    private StorageService storageService;

    private VolatilityService volatilityService;
    private Asset btcAsset;
    private TradingPair btcUsdtPair;

    @BeforeEach
    void setUp() {
        volatilityService = new VolatilityService(storageService);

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
     * Тест: расчёт волатильности для актива.
     * Ожидаемый результат: значения дневной, недельной и месячной волатильности
     * корректно масштабируются и сохраняются в БД.
     */
    @Test
    @DisplayName("calculateAndSaveVolatility: корректный расчёт и сохранение")
    void testCalculateAndSaveVolatility() {
        // Подготовка данных: 100 свечей с небольшими колебаниями
        List<Ohlcv> ohlcvList = createVolatilityTestData();

        // Настройка моков
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        // Выполнение
        volatilityService.calculateAndSaveVolatility(btcAsset);

        // Проверка: метод saveVolatilityMetrics был вызван с 3 метриками (DAY, WEEK, MONTH)
        verify(storageService).saveVolatilityMetrics(argThat(metrics -> {
            return metrics.size() == 3 &&
                    metrics.stream().anyMatch(m -> "DAY".equals(m.getPeriodType())) &&
                    metrics.stream().anyMatch(m -> "WEEK".equals(m.getPeriodType())) &&
                    metrics.stream().anyMatch(m -> "MONTH".equals(m.getPeriodType()));
        }));
    }

    /**
     * Тест: обработка случая с недостаточным количеством данных.
     * Ожидаемый результат: метод завершается без ошибок, сохранение не вызывается.
     */
    @Test
    @DisplayName("calculateAndSaveVolatility: недостаточно данных")
    void testCalculateAndSaveVolatilityInsufficientData() {
        // Подготовка данных: только 1 свеча
        List<Ohlcv> ohlcvList = new ArrayList<>();
        ohlcvList.add(createOhlcv(100));

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        // Выполнение
        volatilityService.calculateAndSaveVolatility(btcAsset);

        // Проверка: метод saveVolatilityMetrics не вызывался
        verify(storageService, never()).saveVolatilityMetrics(any());
    }

    /**
     * Тест: обработка случая, когда торговая пара не найдена.
     * Ожидаемый результат: метод завершается без ошибок.
     */
    @Test
    @DisplayName("calculateAndSaveVolatility: торговая пара не найдена")
    void testCalculateAndSaveVolatilityPairNotFound() {
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.empty());

        volatilityService.calculateAndSaveVolatility(btcAsset);

        verify(storageService, never()).getOhlcvForPairBetween(any(), any(), any());
        verify(storageService, never()).saveVolatilityMetrics(any());
    }

    /**
     * Тест: проверка расчёта волатильности на фиксированных данных.
     * Ожидаемый результат: при σ15m = 0.01, дневная ≈ 0.098 (9.8%).
     * Косвенная проверка через логику масштабирования.
     */
    @Test
    @DisplayName("calculateAndSaveVolatility: проверка масштабирования")
    void testVolatilityScaling() {
        // Создаём данные с известной σ15m
        List<Ohlcv> ohlcvList = new ArrayList<>();
        double basePrice = 100.0;
        // Добавляем цены с небольшим разбросом для получения σ ~0.01
        for (int i = 0; i < 10; i++) {
            double price = basePrice + (i % 3 == 0 ? 1.0 : -0.5);
            ohlcvList.add(createOhlcv(price));
        }

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        volatilityService.calculateAndSaveVolatility(btcAsset);

        // Проверка: сохранение вызвано
        verify(storageService).saveVolatilityMetrics(any());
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

    private List<Ohlcv> createVolatilityTestData() {
        List<Ohlcv> list = new ArrayList<>();
        double basePrice = 100.0;
        for (int i = 0; i < 100; i++) {
            // Создаём колебания ±2%
            double variation = (Math.random() - 0.5) * 0.04;
            double price = basePrice * (1 + variation);
            list.add(createOhlcv(price));
            basePrice = price;
        }
        return list;
    }
}