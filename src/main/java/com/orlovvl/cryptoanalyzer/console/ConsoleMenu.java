package com.orlovvl.cryptoanalyzer.console;

import com.orlovvl.cryptoanalyzer.analytics.service.AnalyticsOrchestrator;
import com.orlovvl.cryptoanalyzer.analytics.service.RankingService;
import com.orlovvl.cryptoanalyzer.loader.service.DataLoaderService;
import com.orlovvl.cryptoanalyzer.reporting.PdfReportGenerator;
import com.orlovvl.cryptoanalyzer.storage.entity.AnomalyEvent;
import com.orlovvl.cryptoanalyzer.storage.entity.Forecast;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConsoleMenu {

    private final DataLoaderService dataLoaderService;
    private final AnalyticsOrchestrator analyticsOrchestrator;
    private final PdfReportGenerator pdfReportGenerator;
    private final StorageService storageService;
    private final RankingService rankingService;

    @Autowired
    @Lazy
    private ConsoleMenu self;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final ZoneId USER_ZONE = ZoneId.of("Europe/Moscow");

    private String formatDateTimeUser(LocalDateTime utcTime) {
        if (utcTime == null) return "N/A";
        ZonedDateTime userTime = utcTime.atZone(ZoneId.of("UTC")).withZoneSameInstant(USER_ZONE);
        return userTime.format(DATE_FORMATTER);
    }

    public void start() {
        boolean hasData = storageService.hasAnyOhlcvData();
        if (!hasData) {
            log.info("База данных пуста. Запускаем полное восстановление за последние 32 дня...");
            try {
                dataLoaderService.fullRestore();
            } catch (Exception e) {
                log.error("Ошибка при начальной загрузке данных: {}", e.getMessage(), e);
            }
        }

        Scanner scanner = new Scanner(System.in);
        boolean exit = false;

        while (!exit) {
            System.out.println("\nДобро пожаловать в систему анализа криптовалют!");
            System.out.println("Выберите действие:");
            System.out.println("1. Обновить данные с последней сохранённой записи (быстрое обновление)");
            System.out.println("2. Восстановить пропуски за последние 32 дня (полное сканирование)");
            System.out.println("3. Выполнить полный анализ (расчёт всех метрик)");
            System.out.println("4. Сформировать PDF-отчёт за последние 7 дней");
            System.out.println("5. Показать последние 10 аномалий (в консоли)");
            System.out.println("6. Показать текущие прогнозы (в консоли)");
            System.out.println("7. Показать рейтинги активов (в консоли)");
            System.out.println("0. Выход");
            System.out.print("Ваш выбор: ");

            String input = scanner.nextLine().trim();
            try {
                int choice = Integer.parseInt(input);
                switch (choice) {
                    case 1 -> {
                        dataLoaderService.quickUpdate();
                        System.out.println("Данные обновлены. Для расчёта метрик выполните пункт 3.");
                    }
                    case 2 -> {
                        dataLoaderService.fullRestore();
                        System.out.println("Данные восстановлены. Для расчёта метрик выполните пункт 3.");
                    }
                    case 3 -> {
                        analyticsOrchestrator.runAllAnalytics();
                        System.out.println("Анализ выполнен.");
                    }
                    case 4 -> {
                        String path = pdfReportGenerator.generateFullReport(LocalDateTime.now(ZoneId.of("UTC")));
                        System.out.println("PDF-отчёт создан: " + path);
                    }
                    case 5 -> self.showAnomalies();
                    case 6 -> self.showForecasts();
                    case 7 -> rankingService.printRankings();
                    case 0 -> {
                        exit = true;
                        System.out.println("Выход из программы.");
                    }
                    default -> System.out.println("Неверный выбор. Попробуйте снова.");
                }
            } catch (NumberFormatException e) {
                System.out.println("Пожалуйста, введите число из списка.");
            } catch (Exception e) {
                System.err.println("Ошибка при выполнении команды: " + e.getMessage());
                log.error("Ошибка в меню", e);
            }
        }
        scanner.close();
        System.exit(0);
    }

    @Transactional(readOnly = true)
    public void showAnomalies() {
        List<AnomalyEvent> anomalies = storageService.getLastAnomalies();
        if (anomalies.isEmpty()) {
            System.out.println("Аномалий не обнаружено.");
            return;
        }
        anomalies.sort((a1, a2) -> a2.getTimestamp().compareTo(a1.getTimestamp()));

        System.out.println("\n=== Обнаруженные аномалии (время МСК UTC+3) ===");
        System.out.println("Аномалия — это событие, когда цена или объём торгов значительно отклоняются от нормы.");
        System.out.println("Типы: PRICE_SPIKE — резкий скачок цены, VOLUME_SPIKE — резкий скачок объёма.");
        System.out.println("Степень: HIGH — высокая уверенность в аномалии, MEDIUM — средняя.\n");
        for (AnomalyEvent anomaly : anomalies) {
            String typeDesc = anomaly.getEventType().equals("PRICE_SPIKE") ? "Скачок цены" : "Скачок объёма";
            String severityDesc = switch (anomaly.getSeverity()) {
                case "HIGH" -> "Высокая уверенность";
                case "MEDIUM" -> "Средняя уверенность";
                default -> "Низкая уверенность";
            };
            String line = String.format("%s | %s | %s | %s | %s",
                    formatDateTimeUser(anomaly.getTimestamp()),
                    anomaly.getAsset().getSymbol(),
                    typeDesc,
                    severityDesc,
                    anomaly.getDescription()
            );
            System.out.println(line);
        }
    }

    @Transactional(readOnly = true)
    public void showForecasts() {
        List<Forecast> forecasts = storageService.getLatestForecasts();
        if (forecasts.isEmpty()) {
            System.out.println("Прогнозы не построены.");
            return;
        }
        System.out.println("\n=== Текущие прогнозы (время МСК UTC+3) ===");
        System.out.println("LINEAR_REGRESSION — прогноз на основе линейной регрессии по историческим данным.");
        System.out.println("SMA — скользящее среднее (справочное значение).");
        System.out.println("EMA — экспоненциальное скользящее среднее (справочное значение).\n");

        var byAsset = forecasts.stream()
                .filter(f -> !"USDT".equals(f.getAsset().getSymbol()))
                .collect(java.util.stream.Collectors.groupingBy(f -> f.getAsset().getSymbol()));

        for (var entry : byAsset.entrySet()) {
            String symbol = entry.getKey();
            System.out.println("Актив: " + symbol);

            List<Forecast> sorted = entry.getValue().stream()
                    .sorted((f1, f2) -> {
                        if (f1.getModelType().equals("LINEAR_REGRESSION") && !f2.getModelType().equals("LINEAR_REGRESSION"))
                            return -1;
                        if (!f1.getModelType().equals("LINEAR_REGRESSION") && f2.getModelType().equals("LINEAR_REGRESSION"))
                            return 1;
                        if (f1.getModelType().equals("LINEAR_REGRESSION") && f2.getModelType().equals("LINEAR_REGRESSION")) {
                            return f1.getForecastTimestamp().compareTo(f2.getForecastTimestamp());
                        }
                        return f1.getModelType().compareTo(f2.getModelType());
                    })
                    .toList();

            for (Forecast f : sorted) {
                String forecastLabel;
                if (f.getModelType().equals("LINEAR_REGRESSION")) {
                    long hoursDiff = java.time.Duration.between(LocalDateTime.now(ZoneId.of("UTC")), f.getForecastTimestamp()).toHours();
                    if (hoursDiff <= 2) {
                        forecastLabel = "Прогноз на 1 час";
                    } else {
                        forecastLabel = "Прогноз на 1 день";
                    }
                } else if (f.getModelType().equals("SMA")) {
                    forecastLabel = "Скользящее среднее (SMA) — справочно";
                } else {
                    forecastLabel = "Экспоненциальное скользящее среднее (EMA) — справочно";
                }

                String line = String.format("  %-30s | Цена: %-12.8f | Объём: %-12.8f | Дата: %s",
                        forecastLabel,
                        f.getPriceForecast() != null ? f.getPriceForecast().doubleValue() : 0.0,
                        f.getVolumeForecast() != null ? f.getVolumeForecast().doubleValue() : 0.0,
                        formatDateTimeUser(f.getForecastTimestamp())
                );
                System.out.println(line);
            }
            System.out.println();
        }
    }
}