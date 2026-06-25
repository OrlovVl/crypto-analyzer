package com.orlovvl.cryptoanalyzer.scheduler;

import com.orlovvl.cryptoanalyzer.loader.service.DataLoaderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class UpdateScheduler {

    private final DataLoaderService dataLoaderService;

    @Scheduled(cron = "${scheduler.cron:0 0/15 * * * *}")
    public void scheduledUpdate() {
        log.info("Запуск автоматического принудительного обновления по расписанию...");
        try {
            dataLoaderService.forceUpdate(); // без проверки времени
            // Анализ не запускается автоматически – только по запросу пользователя (пункт меню 3)
        } catch (Exception e) {
            log.error("Ошибка при автоматическом обновлении: {}", e.getMessage(), e);
        }
    }
}