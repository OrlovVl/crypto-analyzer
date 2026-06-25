package com.orlovvl.cryptoanalyzer.util;

import com.orlovvl.cryptoanalyzer.loader.dto.BinanceKlineResponse;
import com.orlovvl.cryptoanalyzer.loader.dto.CoinGeckoSimplePriceResponse;
import com.orlovvl.cryptoanalyzer.loader.mapper.DataMapper;
import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.MarketCap;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тестирование маппера данных (DataMapper).
 */
class DataMapperTest {

    private DataMapper dataMapper;
    private Asset btcAsset;
    private TradingPair btcUsdtPair;

    @BeforeEach
    void setUp() {
        dataMapper = new DataMapper();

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
     * Тест: преобразование BinanceKlineResponse в Ohlcv.
     * Ожидаемый результат: все поля заполнены корректно.
     */
    @Test
    @DisplayName("toOhlcv: преобразование свечи Binance в сущность Ohlcv")
    void testToOhlcv() {
        BinanceKlineResponse kline = new BinanceKlineResponse();
        kline.setOpenTime(1700000000000L);
        kline.setOpen(new BigDecimal("50000.00"));
        kline.setHigh(new BigDecimal("51000.00"));
        kline.setLow(new BigDecimal("49500.00"));
        kline.setClose(new BigDecimal("50500.00"));
        kline.setVolume(new BigDecimal("123.45"));

        Ohlcv ohlcv = dataMapper.toOhlcv(kline, btcUsdtPair);

        assertNotNull(ohlcv);
        assertEquals(btcUsdtPair, ohlcv.getPair());
        assertEquals(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(1700000000000L), ZoneOffset.UTC),
                ohlcv.getTimestamp());
        assertEquals(new BigDecimal("50000.00"), ohlcv.getOpen());
        assertEquals(new BigDecimal("51000.00"), ohlcv.getHigh());
        assertEquals(new BigDecimal("49500.00"), ohlcv.getLow());
        assertEquals(new BigDecimal("50500.00"), ohlcv.getClose());
        assertEquals(new BigDecimal("123.45"), ohlcv.getVolume());
    }

    /**
     * Тест: преобразование CoinGeckoSimplePriceResponse в список MarketCap.
     * Ожидаемый результат: список MarketCap с корректными значениями.
     */
    @Test
    @DisplayName("toMarketCapList: преобразование ответа CoinGecko в список MarketCap")
    void testToMarketCapList() {
        CoinGeckoSimplePriceResponse response = new CoinGeckoSimplePriceResponse();
        Map<String, Object> btcData = new HashMap<>();
        btcData.put("usd", BigDecimal.valueOf(60000));
        btcData.put("usd_market_cap", BigDecimal.valueOf(1200000000000L));
        response.getData().put("bitcoin", btcData);

        Map<String, Object> ethData = new HashMap<>();
        ethData.put("usd", BigDecimal.valueOf(1800));
        ethData.put("usd_market_cap", BigDecimal.valueOf(200000000000L));
        response.getData().put("ethereum", ethData);

        Asset ethAsset = Asset.builder()
                .id(2L)
                .symbol("ETH")
                .name("Ethereum")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        Map<String, Asset> assetsMap = new HashMap<>();
        assetsMap.put("bitcoin", btcAsset);
        assetsMap.put("ethereum", ethAsset);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        var caps = dataMapper.toMarketCapList(response, assetsMap, now);

        assertEquals(2, caps.size());

        MarketCap btcCap = caps.stream()
                .filter(c -> c.getAsset().getSymbol().equals("BTC"))
                .findFirst()
                .orElse(null);
        assertNotNull(btcCap);
        assertEquals(0, new BigDecimal("1200000000000").compareTo(btcCap.getValue()));

        MarketCap ethCap = caps.stream()
                .filter(c -> c.getAsset().getSymbol().equals("ETH"))
                .findFirst()
                .orElse(null);
        assertNotNull(ethCap);
        assertEquals(0, new BigDecimal("200000000000").compareTo(ethCap.getValue()));
    }

    /**
     * Тест: преобразование ответа CoinGecko с числовыми значениями разных типов.
     * Ожидаемый результат: все значения корректно преобразуются в BigDecimal.
     */
    @Test
    @DisplayName("toMarketCapList: обработка разных числовых типов от CoinGecko")
    void testToMarketCapListWithDifferentNumberTypes() {
        CoinGeckoSimplePriceResponse response = new CoinGeckoSimplePriceResponse();
        Map<String, Object> btcData = new HashMap<>();
        btcData.put("usd", 60000);
        btcData.put("usd_market_cap", 1200000000000L);
        response.getData().put("bitcoin", btcData);

        Map<String, Object> ethData = new HashMap<>();
        ethData.put("usd", "1800.50");
        ethData.put("usd_market_cap", "200000000000.00");
        response.getData().put("ethereum", ethData);

        Asset ethAsset = Asset.builder()
                .id(2L)
                .symbol("ETH")
                .name("Ethereum")
                .addedDate(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        Map<String, Asset> assetsMap = new HashMap<>();
        assetsMap.put("bitcoin", btcAsset);
        assetsMap.put("ethereum", ethAsset);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        var caps = dataMapper.toMarketCapList(response, assetsMap, now);

        assertEquals(2, caps.size());

        MarketCap btcCap = caps.stream()
                .filter(c -> c.getAsset().getSymbol().equals("BTC"))
                .findFirst()
                .orElse(null);
        assertNotNull(btcCap);
        // Сравниваем как BigDecimal через compareTo
        assertEquals(0, new BigDecimal("1200000000000").compareTo(btcCap.getValue()));

        MarketCap ethCap = caps.stream()
                .filter(c -> c.getAsset().getSymbol().equals("ETH"))
                .findFirst()
                .orElse(null);
        assertNotNull(ethCap);
        assertEquals(0, new BigDecimal("200000000000.00").compareTo(ethCap.getValue()));
    }

    /**
     * Тест: toMarketCap выбрасывает IllegalArgumentException при null аргументах.
     */
    @Test
    @DisplayName("toMarketCap: проверка валидации null аргументов")
    void testToMarketCapNullValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> dataMapper.toMarketCap(null, BigDecimal.ONE, LocalDateTime.now(ZoneOffset.UTC)));
        assertThrows(IllegalArgumentException.class,
                () -> dataMapper.toMarketCap(btcAsset, null, LocalDateTime.now(ZoneOffset.UTC)));
        assertThrows(IllegalArgumentException.class,
                () -> dataMapper.toMarketCap(btcAsset, BigDecimal.ONE, null));
    }
}