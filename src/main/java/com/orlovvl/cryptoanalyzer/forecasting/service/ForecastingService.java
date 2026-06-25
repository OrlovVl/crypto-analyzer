package com.orlovvl.cryptoanalyzer.forecasting.service;

import com.orlovvl.cryptoanalyzer.storage.entity.Asset;
import com.orlovvl.cryptoanalyzer.storage.entity.Forecast;
import com.orlovvl.cryptoanalyzer.storage.entity.Ohlcv;
import com.orlovvl.cryptoanalyzer.storage.entity.TradingPair;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Прогнозирование цены и объёма с помощью линейной регрессии.
 * Дополнительно вычисляем SMA и EMA как справочные индикаторы.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ForecastingService {

    private final StorageService storageService;

    @Value("${forecast.history-days:7}")
    private int historyDays;

    private static final int FORECAST_HOURS = 1;
    private static final int FORECAST_DAYS = 1;

    public void generateAndSaveForecasts(Asset asset) {
        log.info("Генерация прогнозов для {}", asset.getSymbol());

        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) {
            log.warn("Торговая пара для {} не найдена", asset.getSymbol());
            return;
        }

        LocalDateTime from = LocalDateTime.now(ZoneOffset.UTC).minusDays(historyDays);
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneOffset.UTC));
        if (ohlcvList.size() < 5) {
            log.warn("Недостаточно данных для прогнозирования для {}", asset.getSymbol());
            return;
        }

        // Преобразуем временные метки в числовые значения (x) – количество минут с начала данных
        LocalDateTime firstTimestamp = ohlcvList.getFirst().getTimestamp();
        List<Double> xValues = ohlcvList.stream()
                .map(o -> (double) java.time.Duration.between(firstTimestamp, o.getTimestamp()).toMinutes())
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);

        List<Double> priceValues = ohlcvList.stream().map(o -> o.getClose().doubleValue()).collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        List<Double> volumeValues = ohlcvList.stream().map(o -> o.getVolume().doubleValue()).collect(ArrayList::new, ArrayList::add, ArrayList::addAll);

        // Вычисляем коэффициенты регрессии для цены и объёма
        double[] priceReg = calculateRegression(xValues, priceValues);
        double priceIntercept = priceReg[0];
        double priceSlope = priceReg[1];

        double[] volumeReg = calculateRegression(xValues, volumeValues);
        double volumeIntercept = volumeReg[0];
        double volumeSlope = volumeReg[1];

        // Последняя метка времени
        double lastX = xValues.getLast();

        // Прогноз на 1 час (60 минут)
        double forecastHourPrice = priceIntercept + priceSlope * (lastX + 60);
        double forecastHourVolume = volumeIntercept + volumeSlope * (lastX + 60);

        // Прогноз на 1 день (1440 минут)
        double forecastDayPrice = priceIntercept + priceSlope * (lastX + 1440);
        double forecastDayVolume = volumeIntercept + volumeSlope * (lastX + 1440);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<Forecast> forecasts = new ArrayList<>();

        // Сохраняем прогнозы по линейной регрессии
        forecasts.add(Forecast.builder()
                .asset(asset)
                .forecastTimestamp(now.plusHours(FORECAST_HOURS))
                .priceForecast(BigDecimal.valueOf(forecastHourPrice).setScale(8, RoundingMode.HALF_UP))
                .volumeForecast(BigDecimal.valueOf(forecastHourVolume).setScale(8, RoundingMode.HALF_UP))
                .modelType("LINEAR_REGRESSION")
                .createdAt(now)
                .build());

        forecasts.add(Forecast.builder()
                .asset(asset)
                .forecastTimestamp(now.plusDays(FORECAST_DAYS))
                .priceForecast(BigDecimal.valueOf(forecastDayPrice).setScale(8, RoundingMode.HALF_UP))
                .volumeForecast(BigDecimal.valueOf(forecastDayVolume).setScale(8, RoundingMode.HALF_UP))
                .modelType("LINEAR_REGRESSION")
                .createdAt(now)
                .build());

        // Дополнительно SMA и EMA как справочные (последнее сглаженное значение)
        // Вычисляем SMA за последние 12 периодов (3 часа) и 24 периода (6 часов)
        if (ohlcvList.size() >= 12) {
            double sma12 = ohlcvList.subList(ohlcvList.size() - 12, ohlcvList.size()).stream()
                    .mapToDouble(o -> o.getClose().doubleValue()).average().orElse(0.0);
            forecasts.add(Forecast.builder()
                    .asset(asset)
                    .forecastTimestamp(now)
                    .priceForecast(BigDecimal.valueOf(sma12).setScale(8, RoundingMode.HALF_UP))
                    .modelType("SMA")
                    .createdAt(now)
                    .build());
        }
        if (ohlcvList.size() >= 24) {
            double sma24 = ohlcvList.subList(ohlcvList.size() - 24, ohlcvList.size()).stream()
                    .mapToDouble(o -> o.getClose().doubleValue()).average().orElse(0.0);
            forecasts.add(Forecast.builder()
                    .asset(asset)
                    .forecastTimestamp(now)
                    .priceForecast(BigDecimal.valueOf(sma24).setScale(8, RoundingMode.HALF_UP))
                    .modelType("SMA")
                    .createdAt(now)
                    .build());
        }

        // EMA (экспоненциальное сглаживание) – упрощённо
        if (ohlcvList.size() >= 12) {
            double alpha = 2.0 / (12 + 1);
            double ema = ohlcvList.getFirst().getClose().doubleValue();
            for (int i = 1; i < ohlcvList.size(); i++) {
                ema = alpha * ohlcvList.get(i).getClose().doubleValue() + (1 - alpha) * ema;
            }
            forecasts.add(Forecast.builder()
                    .asset(asset)
                    .forecastTimestamp(now)
                    .priceForecast(BigDecimal.valueOf(ema).setScale(8, RoundingMode.HALF_UP))
                    .modelType("EMA")
                    .createdAt(now)
                    .build());
        }

        storageService.saveForecasts(forecasts);
        log.info("Сохранено {} прогнозов для {}", forecasts.size(), asset.getSymbol());
    }

    private double[] calculateRegression(List<Double> x, List<Double> y) {
        SimpleRegression regression = new SimpleRegression();
        for (int i = 0; i < x.size(); i++) {
            regression.addData(x.get(i), y.get(i));
        }
        return new double[]{regression.getIntercept(), regression.getSlope()};
    }
}