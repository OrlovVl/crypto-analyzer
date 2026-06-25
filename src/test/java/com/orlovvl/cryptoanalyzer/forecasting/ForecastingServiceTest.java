package com.orlovvl.cryptoanalyzer.forecasting;

import com.orlovvl.cryptoanalyzer.forecasting.service.ForecastingService;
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
import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование сервиса прогнозирования (ForecastingService).
 * Тестируем только сценарии с недостатком данных и отсутствием торговой пары.
 */
@ExtendWith(MockitoExtension.class)
class ForecastingServiceTest {

    @Mock
    private StorageService storageService;

    private ForecastingService forecastingService;
    private Asset btcAsset;
    private TradingPair btcUsdtPair;

    @BeforeEach
    void setUp() {
        forecastingService = new ForecastingService(storageService);

        btcAsset = Asset.builder()
                .id(1L)
                .symbol("BTC")
                .name("Bitcoin")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        btcUsdtPair = TradingPair.builder()
                .id(1L)
                .pairSymbol("BTCUSDT")
                .build();
    }

    /**
     * Тест: обработка случая с недостаточным количеством данных (< 5 свечей).
     * Ожидаемый результат: метод завершается без сохранения прогнозов.
     */
    @Test
    @DisplayName("generateAndSaveForecasts: недостаточно данных (< 5)")
    void testGenerateAndSaveForecastsInsufficientData() {
        // Подготовка данных: только 3 свечи
        List<Ohlcv> ohlcvList = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ohlcvList.add(createOhlcv(100 + i));
        }

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(ohlcvList);

        // Выполнение
        forecastingService.generateAndSaveForecasts(btcAsset);

        // Проверка: метод saveForecasts не вызывался
        verify(storageService, never()).saveForecasts(any());
    }

    /**
     * Тест: обработка случая, когда торговая пара не найдена.
     * Ожидаемый результат: метод завершается без сохранения прогнозов.
     */
    @Test
    @DisplayName("generateAndSaveForecasts: торговая пара не найдена")
    void testGenerateAndSaveForecastsPairNotFound() {
        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.empty());

        forecastingService.generateAndSaveForecasts(btcAsset);

        verify(storageService, never()).getOhlcvForPairBetween(any(), any(), any());
        verify(storageService, never()).saveForecasts(any());
    }

    /**
     * Тест: обработка USDT.
     * Ожидаемый результат: метод пытается найти пару, но не находит (так как USDTUSDT не существует),
     * и завершается без сохранения прогнозов.
     */
    @Test
    @DisplayName("generateAndSaveForecasts: USDT игнорируется")
    void testGenerateAndSaveForecastsSkipsUSDT() {
        Asset usdt = Asset.builder()
                .id(3L)
                .symbol("USDT")
                .name("Tether")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        // Важно: USDT пытается найти пару USDTUSDT, но её нет
        when(storageService.findTradingPairBySymbol("USDTUSDT"))
                .thenReturn(Optional.empty());

        forecastingService.generateAndSaveForecasts(usdt);

        // Проверяем, что метод findTradingPairBySymbol вызывался для USDTUSDT
        verify(storageService).findTradingPairBySymbol("USDTUSDT");
        // Проверяем, что saveForecasts не вызывался
        verify(storageService, never()).saveForecasts(any());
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
}