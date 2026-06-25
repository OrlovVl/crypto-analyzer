package com.orlovvl.cryptoanalyzer.storage;

import com.orlovvl.cryptoanalyzer.storage.entity.*;
import com.orlovvl.cryptoanalyzer.storage.repository.*;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование сервиса хранения (StorageService).
 */
@ExtendWith(MockitoExtension.class)
class StorageServiceTest {

    @Mock
    private AssetRepository assetRepository;
    @Mock
    private ExchangeRepository exchangeRepository;
    @Mock
    private TradingPairRepository tradingPairRepository;
    @Mock
    private OhlcvRepository ohlcvRepository;
    @Mock
    private MarketCapRepository marketCapRepository;
    @Mock
    private VolatilityMetricRepository volatilityMetricRepository;
    @Mock
    private CorrelationMetricRepository correlationMetricRepository;
    @Mock
    private AnomalyEventRepository anomalyEventRepository;
    @Mock
    private ForecastRepository forecastRepository;
    @Mock
    private AppConfigRepository appConfigRepository;

    private StorageService storageService;
    private TradingPair testPair;
    private Ohlcv testOhlcv;

    @BeforeEach
    void setUp() {
        storageService = new StorageService(
                assetRepository, exchangeRepository, tradingPairRepository,
                ohlcvRepository, marketCapRepository, volatilityMetricRepository,
                correlationMetricRepository, anomalyEventRepository,
                forecastRepository, appConfigRepository
        );

        testPair = TradingPair.builder()
                .id(1L)
                .pairSymbol("BTCUSDT")
                .build();

        testOhlcv = Ohlcv.builder()
                .pair(testPair)
                .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                .open(BigDecimal.ONE)
                .high(BigDecimal.TEN)
                .low(BigDecimal.ZERO)
                .close(BigDecimal.valueOf(5))
                .volume(BigDecimal.valueOf(100))
                .build();
    }

    /**
     * Тест: сохранение OHLCV с дубликатами.
     * Ожидаемый результат: дубликаты игнорируются, остальные сохраняются.
     */
    @Test
    @DisplayName("saveOhlcv: дубликаты игнорируются, остальные сохраняются")
    void testSaveOhlcvWithDuplicates() {
        List<Ohlcv> ohlcvList = List.of(testOhlcv, testOhlcv, testOhlcv);

        // Используем doAnswer вместо doNothing для void метода
        doAnswer(invocation -> {
            // Просто ничего не делаем, имитируя успешное сохранение
            return null;
        }).when(ohlcvRepository).save(any());

        // Выполнение
        storageService.saveOhlcv(ohlcvList);

        // Проверка: save вызван 3 раза
        verify(ohlcvRepository, times(3)).save(any());
    }

    /**
     * Тест: сохранение OHLCV с ошибкой DataIntegrityViolationException.
     * Ожидаемый результат: ошибка перехватывается, выполнение продолжается.
     */
    @Test
    @DisplayName("saveOhlcv: DataIntegrityViolationException перехватывается")
    void testSaveOhlcvWithDataIntegrityError() {
        List<Ohlcv> ohlcvList = List.of(testOhlcv);

        doThrow(new DataIntegrityViolationException("Duplicate key"))
                .when(ohlcvRepository).save(any());

        // Выполнение (не должно выбросить исключение)
        assertDoesNotThrow(() -> storageService.saveOhlcv(ohlcvList));

        verify(ohlcvRepository).save(any());
    }

    /**
     * Тест: findAssetBySymbol возвращает актив при наличии.
     * Ожидаемый результат: Optional с активом.
     */
    @Test
    @DisplayName("findAssetBySymbol: возвращает актив при наличии")
    void testFindAssetBySymbol() {
        Asset expected = Asset.builder()
                .id(1L)
                .symbol("BTC")
                .name("Bitcoin")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        when(assetRepository.findBySymbol("BTC"))
                .thenReturn(Optional.of(expected));

        Optional<Asset> result = storageService.findAssetBySymbol("BTC");

        assertTrue(result.isPresent());
        assertEquals("BTC", result.get().getSymbol());
    }

    /**
     * Тест: findAssetBySymbol возвращает пустой Optional.
     * Ожидаемый результат: Optional.empty().
     */
    @Test
    @DisplayName("findAssetBySymbol: возвращает пустой Optional при отсутствии")
    void testFindAssetBySymbolNotFound() {
        when(assetRepository.findBySymbol("XRP"))
                .thenReturn(Optional.empty());

        Optional<Asset> result = storageService.findAssetBySymbol("XRP");

        assertTrue(result.isEmpty());
    }

    /**
     * Тест: updateLastUpdateTime сохраняет время в конфигурацию.
     * Ожидаемый результат: метод setConfigValue вызван с правильным ключом.
     */
    @Test
    @DisplayName("updateLastUpdateTime: сохраняет время в конфигурацию")
    void testUpdateLastUpdateTime() {
        when(appConfigRepository.findById("last_update_time"))
                .thenReturn(Optional.empty());
        when(appConfigRepository.save(any(AppConfig.class)))
                .thenReturn(AppConfig.builder().key("last_update_time").value(LocalDateTime.now(ZoneOffset.UTC).toString()).build());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        storageService.updateLastUpdateTime(now);

        verify(appConfigRepository).save(argThat(config ->
                "last_update_time".equals(config.getKey()) &&
                        config.getValue() != null
        ));
    }
}