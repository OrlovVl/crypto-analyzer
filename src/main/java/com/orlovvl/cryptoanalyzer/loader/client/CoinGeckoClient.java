package com.orlovvl.cryptoanalyzer.loader.client;

import com.orlovvl.cryptoanalyzer.loader.dto.CoinGeckoSimplePriceResponse;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Slf4j
public class CoinGeckoClient {

    private final WebClient webClient;
    private final String apiKey;
    private final int requestsPerMinute;
    private final int monthlyLimit;
    private final StorageService storageService;

    private final AtomicInteger requestsThisMinute = new AtomicInteger(0);
    private final AtomicInteger requestsThisMonth = new AtomicInteger(0);
    private volatile long minuteStartTime = System.currentTimeMillis();
    private volatile YearMonth currentMonth = YearMonth.now();

    public CoinGeckoClient(WebClient.Builder webClientBuilder,
                           @Value("${api.coingecko.base-url}") String baseUrl,
                           @Value("${api.coingecko.api-key}") String apiKey,
                           @Value("${api.coingecko.requests-per-minute:30}") int requestsPerMinute,
                           @Value("${api.coingecko.monthly-limit:10000}") int monthlyLimit,
                           StorageService storageService) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.requestsPerMinute = requestsPerMinute;
        this.monthlyLimit = monthlyLimit;
        this.storageService = storageService;

        if (this.apiKey == null || this.apiKey.isEmpty()) {
            log.error("CoinGecko API key не установлен! Установите переменную окружения COINGECKO_API_KEY.");
            throw new IllegalStateException("CoinGecko API key is required");
        }

        restoreMonthlyCounter();
    }

    private void restoreMonthlyCounter() {
        try {
            String monthKey = "coingecko_month";
            String counterKey = "coingecko_monthly_requests";

            String savedMonth = storageService.getConfigValue(monthKey).orElse(null);
            String savedCounter = storageService.getConfigValue(counterKey).orElse("0");

            YearMonth now = YearMonth.now();
            if (savedMonth != null && savedMonth.equals(now.toString())) {
                int counter = Integer.parseInt(savedCounter);
                requestsThisMonth.set(counter);
                currentMonth = now;
                log.info("Восстановлен счётчик CoinGecko за месяц {}: {}", now, counter);
            } else {
                requestsThisMonth.set(0);
                currentMonth = now;
                storageService.setConfigValue(monthKey, now.toString());
                storageService.setConfigValue(counterKey, "0");
                log.info("Сброшен счётчик CoinGecko для нового месяца {}", now);
            }
        } catch (Exception e) {
            log.warn("Не удалось восстановить счётчик CoinGecko из БД: {}", e.getMessage());
        }
    }

    private void saveMonthlyCounter() {
        try {
            storageService.setConfigValue("coingecko_monthly_requests", String.valueOf(requestsThisMonth.get()));
        } catch (Exception e) {
            log.warn("Не удалось сохранить счётчик CoinGecko в БД: {}", e.getMessage());
        }
    }

    public CoinGeckoSimplePriceResponse getSimplePrice(String ids, String vsCurrency) {
        waitIfRateLimited();
        checkMonthlyLimit();

        Mono<CoinGeckoSimplePriceResponse> responseMono = webClient.get()
                .uri(uriBuilder -> uriBuilder.path("/simple/price")
                        .queryParam("ids", ids)
                        .queryParam("vs_currencies", vsCurrency)
                        .queryParam("include_market_cap", "true")
                        .queryParam("x_cg_demo_api_key", apiKey)
                        .build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp -> {
                    log.error("Ошибка CoinGecko API: статус {}, тело ответа будет проигнорировано", resp.statusCode());
                    return Mono.error(new RuntimeException("CoinGecko API error: " + resp.statusCode()));
                })
                .bodyToMono(CoinGeckoSimplePriceResponse.class)
                .retryWhen(Retry.fixedDelay(5, Duration.ofSeconds(5)))
                .doOnSuccess(response -> {
                    if (response != null && response.getData() != null && !response.getData().isEmpty()) {
                        log.info("Успешно получены данные от CoinGecko: активы={}", response.getData().keySet());
                    } else {
                        log.warn("Ответ от CoinGecko содержит пустые данные. Ответ: {}", response);
                    }
                })
                .doOnError(e -> log.error("Ошибка при запросе к CoinGecko: {}", e.getMessage()));

        CoinGeckoSimplePriceResponse response = responseMono.block();

        incrementCounters();

        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return response;
    }

    private void waitIfRateLimited() {
        long now = System.currentTimeMillis();
        if (now - minuteStartTime > 60000) {
            requestsThisMinute.set(0);
            minuteStartTime = now;
        }
        if (requestsThisMinute.get() >= requestsPerMinute) {
            long sleepMillis = 60000 - (now - minuteStartTime) + 1000;
            log.warn("Достигнут лимит CoinGecko ({} запросов/мин), ожидание {} мс", requestsPerMinute, sleepMillis);
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            requestsThisMinute.set(0);
            minuteStartTime = System.currentTimeMillis();
        }
    }

    private void checkMonthlyLimit() {
        YearMonth now = YearMonth.now();
        if (!now.equals(currentMonth)) {
            requestsThisMonth.set(0);
            currentMonth = now;
            storageService.setConfigValue("coingecko_month", now.toString());
            storageService.setConfigValue("coingecko_monthly_requests", "0");
            log.info("Начат новый месяц {}, счётчик сброшен", now);
        }

        if (requestsThisMonth.get() >= monthlyLimit) {
            log.error("Достигнут месячный лимит CoinGecko ({} запросов). Дальнейшие запросы невозможны.", monthlyLimit);
            throw new RuntimeException("Monthly CoinGecko limit exceeded");
        }

        if (requestsThisMonth.get() >= monthlyLimit - 10) {
            log.warn("Внимание! Осталось менее 10 запросов до месячного лимита CoinGecko ({}).", monthlyLimit);
        }
    }

    private void incrementCounters() {
        requestsThisMinute.incrementAndGet();
        requestsThisMonth.incrementAndGet();
        saveMonthlyCounter();
    }
}