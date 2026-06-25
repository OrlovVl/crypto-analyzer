package com.orlovvl.cryptoanalyzer.loader.client;

import com.orlovvl.cryptoanalyzer.loader.dto.BinanceKlineResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Slf4j
public class BinanceClient {

    private final WebClient webClient;
    private final int weightLimit;
    private final AtomicInteger usedWeight = new AtomicInteger(0);
    private volatile long weightResetTime = System.currentTimeMillis();

    public BinanceClient(WebClient.Builder webClientBuilder,
                         @Value("${api.binance.base-url}") String baseUrl,
                         @Value("${api.binance.weight-limit:6000}") int weightLimit) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
        this.weightLimit = weightLimit;
    }

    public List<BinanceKlineResponse> getKlines(String symbol, Long startTimeMillis, Long endTimeMillis) {
        List<BinanceKlineResponse> allKlines = new ArrayList<>();
        Long currentStart = startTimeMillis;
        int limit = 1000;

        while (currentStart < endTimeMillis) {
            waitIfWeightLimitReached();

            Long finalCurrentStart = currentStart;

            List<List<Object>> response = webClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v3/klines")
                            .queryParam("symbol", symbol)
                            .queryParam("interval", "15m")
                            .queryParam("startTime", finalCurrentStart)
                            .queryParam("limit", limit)
                            .build())
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, resp -> {
                        log.error("Ошибка Binance API: {} {}", resp.statusCode(), resp.statusCode().value());
                        if (resp.statusCode().value() == 429) {
                            log.warn("Превышен лимит запросов (429), необходимо подождать");
                        }
                        return Mono.error(new RuntimeException("Binance API error: " + resp.statusCode()));
                    })
                    .bodyToMono(new ParameterizedTypeReference<List<List<Object>>>() {})
                    .retryWhen(Retry.fixedDelay(3, Duration.ofSeconds(5)))
                    .block();

            if (response == null || response.isEmpty()) {
                break;
            }

            for (List<Object> row : response) {
                BinanceKlineResponse kline = new BinanceKlineResponse();
                kline.setOpenTime(asLong(row.get(0)));
                kline.setOpen(asBigDecimal(row.get(1)));
                kline.setHigh(asBigDecimal(row.get(2)));
                kline.setLow(asBigDecimal(row.get(3)));
                kline.setClose(asBigDecimal(row.get(4)));
                kline.setVolume(asBigDecimal(row.get(5)));
                allKlines.add(kline);
            }

            usedWeight.addAndGet(2);
            weightResetTime = System.currentTimeMillis();

            if (response.size() < limit) {
                break;
            }

            // Берём последнюю свечу и сдвигаем startTime на 1 мс после её открытия
            Long lastOpenTime = asLong(response.getLast().getFirst());
            currentStart = lastOpenTime + 1;
        }

        log.info("Загружено {} свечей для пары {}", allKlines.size(), symbol);
        return allKlines;
    }

    private Long asLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.parseLong(value.toString());
    }

    private BigDecimal asBigDecimal(Object value) {
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        return new BigDecimal(value.toString());
    }

    private void waitIfWeightLimitReached() {
        long now = System.currentTimeMillis();
        if (now - weightResetTime > 60000) {
            usedWeight.set(0);
            weightResetTime = now;
        }

        int currentWeight = usedWeight.get();
        if (currentWeight >= weightLimit - 10) {
            long sleepMillis = 60000 - (now % 60000);
            log.warn("Достигнут лимит веса Binance ({}), ожидание {} мс", currentWeight, sleepMillis);
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            usedWeight.set(0);
            weightResetTime = System.currentTimeMillis();
        }
    }
}