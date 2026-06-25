package com.orlovvl.cryptoanalyzer.statistics;

import com.orlovvl.cryptoanalyzer.statistics.service.CorrelationService;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.CorrelationMetric;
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
 * Тестирование сервиса корреляций (CorrelationService).
 */
@ExtendWith(MockitoExtension.class)
class CorrelationServiceTest {

    @Mock
    private StorageService storageService;

    private CorrelationService correlationService;
    private Asset btcAsset;
    private Asset ethAsset;
    private TradingPair btcUsdtPair;
    private TradingPair ethUsdtPair;

    @BeforeEach
    void setUp() {
        correlationService = new CorrelationService(storageService);

        btcAsset = Asset.builder().id(1L).symbol("BTC").name("Bitcoin").build();
        ethAsset = Asset.builder().id(2L).symbol("ETH").name("Ethereum").build();

        btcUsdtPair = TradingPair.builder().id(1L).pairSymbol("BTCUSDT").build();
        ethUsdtPair = TradingPair.builder().id(2L).pairSymbol("ETHUSDT").build();
    }

    /**
     * Тест: расчёт корреляции между BTC и ETH.
     * Ожидаемый результат: корреляция > 0.5 (положительная)
     * на синтетических данных с одинаковым трендом.
     * Используем данные с чётко выраженной корреляцией (без случайного шума).
     */
    @Test
    @DisplayName("calculateAndSaveCorrelations: корреляция между BTC и ETH положительная")
    void testCalculateAndSaveCorrelations() {
        List<Asset> assets = List.of(btcAsset, ethAsset);

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.findTradingPairBySymbol("ETHUSDT"))
                .thenReturn(Optional.of(ethUsdtPair));

        // Создаём синхронизированные данные для BTC и ETH с чёткой корреляцией
        // Без случайного шума, чтобы корреляция была максимальной
        when(storageService.getOhlcvForPairBetween(eq(btcUsdtPair), any(), any()))
                .thenReturn(createCorrelatedData(100.0, 30, 0.5)); // BTC: startPrice=100, step=0.5
        when(storageService.getOhlcvForPairBetween(eq(ethUsdtPair), any(), any()))
                .thenReturn(createCorrelatedData(200.0, 30, 0.5)); // ETH: startPrice=200, step=0.5

        correlationService.calculateAndSaveCorrelations(assets);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<CorrelationMetric>> captor = ArgumentCaptor.forClass(List.class);
        verify(storageService).saveCorrelationMetrics(captor.capture());

        List<CorrelationMetric> saved = captor.getValue();
        assertEquals(1, saved.size());

        CorrelationMetric metric = saved.getFirst();
        assertNotNull(metric.getPearsonCoef());
        assertNotNull(metric.getSpearmanCoef());

        // Корреляция должна быть высокой (близкой к 1) из-за одинакового тренда
        assertTrue(metric.getPearsonCoef() > 0.9,
                "Pearson должен быть > 0.9, получено: " + metric.getPearsonCoef());
        assertTrue(metric.getSpearmanCoef() > 0.9,
                "Spearman должен быть > 0.9, получено: " + metric.getSpearmanCoef());
    }

    /**
     * Тест: расчёт корреляции при недостатке данных.
     * Ожидаемый результат: метод завершается без сохранения.
     */
    @Test
    @DisplayName("calculateAndSaveCorrelations: недостаточно данных")
    void testCalculateAndSaveCorrelationsInsufficientData() {
        List<Asset> assets = List.of(btcAsset, ethAsset);

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.of(btcUsdtPair));
        when(storageService.findTradingPairBySymbol("ETHUSDT"))
                .thenReturn(Optional.of(ethUsdtPair));

        when(storageService.getOhlcvForPairBetween(any(), any(), any()))
                .thenReturn(List.of());

        correlationService.calculateAndSaveCorrelations(assets);

        verify(storageService, never()).saveCorrelationMetrics(any());
    }

    /**
     * Тест: обработка случая, когда торговая пара не найдена.
     * Ожидаемый результат: метод завершается без сохранения.
     */
    @Test
    @DisplayName("calculateAndSaveCorrelations: торговая пара не найдена")
    void testCalculateAndSaveCorrelationsPairNotFound() {
        List<Asset> assets = List.of(btcAsset, ethAsset);

        when(storageService.findTradingPairBySymbol("BTCUSDT"))
                .thenReturn(Optional.empty());

        correlationService.calculateAndSaveCorrelations(assets);

        verify(storageService, never()).saveCorrelationMetrics(any());
    }

    /**
     * Создание тестовых данных для корреляции.
     * Создаёт последовательность цен с линейным трендом (без шума)
     * @param startPrice начальная цена
     * @param count количество свечей (дней)
     * @param step шаг изменения цены
     * @return список OHLCV
     */
    private List<Ohlcv> createCorrelatedData(double startPrice, int count, double step) {
        List<Ohlcv> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (int i = 0; i < count; i++) {
            // Чёткий линейный тренд без шума для максимальной корреляции
            double price = startPrice + i * step;
            list.add(Ohlcv.builder()
                    .close(BigDecimal.valueOf(price))
                    .timestamp(now.minusDays(count - i))
                    .volume(BigDecimal.TEN)
                    .build());
        }
        return list;
    }
}