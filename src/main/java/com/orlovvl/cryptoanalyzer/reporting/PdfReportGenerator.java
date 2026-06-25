package com.orlovvl.cryptoanalyzer.reporting;

import com.orlovvl.cryptoanalyzer.analytics.service.RankingService;
import com.orlovvl.cryptoanalyzer.storage.entity.*;
import com.orlovvl.cryptoanalyzer.storage.service.StorageService;
import com.orlovvl.cryptoanalyzer.visualization.ChartGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PdfReportGenerator {

    private final StorageService storageService;
    private final ChartGenerator chartGenerator;
    private final RankingService rankingService;

    @Value("${report.days-back:7}")
    private int daysBack;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final ZoneId USER_ZONE = ZoneId.of("Europe/Moscow");

    private String formatDateTimeUser(LocalDateTime utcTime) {
        if (utcTime == null) return "N/A";
        ZonedDateTime userTime = utcTime.atZone(ZoneId.of("UTC")).withZoneSameInstant(USER_ZONE);
        return userTime.format(DATE_FORMATTER);
    }

    @Transactional(readOnly = true)
    public String generateFullReport(LocalDateTime reportDateUtc) throws IOException {
        File reportsDir = new File("reports");
        if (!reportsDir.exists()) {
            boolean created = reportsDir.mkdirs();
            if (!created) {
                log.warn("Не удалось создать директорию reports");
            }
        }

        String fileName = String.format("reports/crypto_report_%s.pdf",
                reportDateUtc.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")));

        try (PDDocument document = new PDDocument()) {
            addTitlePage(document, reportDateUtc);
            List<Asset> assets = storageService.findAllAssets().stream()
                    .filter(a -> !"USDT".equals(a.getSymbol()))
                    .toList();

            for (Asset asset : assets) {
                addAssetSections(document, asset);
            }

            addComparisonSection(document, assets);
            addCorrelationSection(document);
            addAnomaliesSection(document);
            addForecastSection(document);
            addRankingsSection(document);
            document.save(fileName);
        }

        log.info("PDF-отчёт создан: {}", fileName);
        return fileName;
    }

    private PDType1Font getFont() {
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    }

    private void addTitlePage(PDDocument document, LocalDateTime reportDateUtc) throws IOException {
        PDType1Font font = getFont();
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            cs.beginText();
            cs.setFont(font, 24);
            cs.newLineAtOffset(50, 750);
            cs.showText("Crypto Market Analysis Report");
            cs.endText();

            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, 700);
            cs.showText("Report Date (UTC+3): " + formatDateTimeUser(reportDateUtc));
            cs.endText();

            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, 670);
            cs.showText("Data Period: last " + daysBack + " days");
            cs.endText();

            String lastUpdate = storageService.getLastUpdateTime()
                    .map(this::formatDateTimeUser)
                    .orElse("unknown");
            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, 640);
            cs.showText("Last Data Update (UTC+3): " + lastUpdate);
            cs.endText();

            String assetsStr = storageService.findAllAssets().stream()
                    .filter(a -> !"USDT".equals(a.getSymbol()))
                    .map(Asset::getSymbol)
                    .collect(Collectors.joining(", "));
            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, 610);
            cs.showText("Analyzed Assets: " + assetsStr);
            cs.endText();
        }
    }

    private void addAssetSections(PDDocument document, Asset asset) throws IOException {
        PDType1Font font = getFont();
        TradingPair pair = storageService.findTradingPairBySymbol(asset.getSymbol() + "USDT").orElse(null);
        if (pair == null) return;

        LocalDateTime from = LocalDateTime.now(ZoneId.of("UTC")).minusDays(daysBack);
        LocalDateTime now = LocalDateTime.now(ZoneId.of("UTC"));
        List<Ohlcv> ohlcvList = storageService.getOhlcvForPairBetween(pair, from, now);
        if (ohlcvList.isEmpty()) return;

        List<LocalDateTime> timestamps = ohlcvList.stream().map(Ohlcv::getTimestamp).collect(Collectors.toList());
        List<Double> closes = ohlcvList.stream().map(o -> o.getClose().doubleValue()).collect(Collectors.toList());
        List<Double> volumes = ohlcvList.stream().map(o -> o.getVolume().doubleValue()).collect(Collectors.toList());

        BufferedImage priceChart = chartGenerator.createPriceChart(
                asset.getSymbol() + " - Price (USD)",
                timestamps, closes,
                "Index (15 min step)", "Price (USD)"
        );

        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            float pageWidth = page.getMediaBox().getWidth();
            float pageHeight = page.getMediaBox().getHeight();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(priceChart, "PNG", baos);
            PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, baos.toByteArray(), "image.png");

            float imageWidth = pdImage.getWidth();
            float imageHeight = pdImage.getHeight();
            float scaleX = (pageWidth - 100) / imageWidth;
            float scaleY = (pageHeight - 200) / imageHeight;
            float scale = Math.min(scaleX, scaleY);
            float scaledWidth = imageWidth * scale;
            float scaledHeight = imageHeight * scale;
            float x = (pageWidth - scaledWidth) / 2;
            float y = 100;
            cs.drawImage(pdImage, x, y + 50, scaledWidth, scaledHeight);

            double lastPrice = closes.getLast();
            cs.beginText();
            cs.setFont(font, 12);
            cs.newLineAtOffset(50, 40);
            cs.showText("Latest Price: " + String.format("%.2f USD", lastPrice));
            cs.endText();
        }

        BufferedImage volumeChart = chartGenerator.createPriceChart(
                asset.getSymbol() + " - Volume",
                timestamps, volumes,
                "Index (15 min step)", "Volume"
        );
        addImageToDocument(document, volumeChart);

        addStatsTableWithExplanation(document, asset.getSymbol(), closes, font);

        List<VolatilityMetric> volMetrics = storageService.getVolatilityMetricsForAsset(asset);
        if (!volMetrics.isEmpty()) {
            VolatilityMetric day = volMetrics.stream().filter(m -> "DAY".equals(m.getPeriodType())).findFirst().orElse(null);
            VolatilityMetric week = volMetrics.stream().filter(m -> "WEEK".equals(m.getPeriodType())).findFirst().orElse(null);
            VolatilityMetric month = volMetrics.stream().filter(m -> "MONTH".equals(m.getPeriodType())).findFirst().orElse(null);

            List<String> labels = new ArrayList<>();
            List<Double> values = new ArrayList<>();
            if (day != null) { labels.add("Day"); values.add(day.getValue().doubleValue()); }
            if (week != null) { labels.add("Week"); values.add(week.getValue().doubleValue()); }
            if (month != null) { labels.add("Month"); values.add(month.getValue().doubleValue()); }

            if (!labels.isEmpty()) {
                BufferedImage volChart = chartGenerator.createVolatilityChart(
                        "Volatility - " + asset.getSymbol() + " (%)",
                        labels, values,
                        "Period", "Volatility %"
                );

                PDPage volPage = new PDPage(PDRectangle.A4);
                document.addPage(volPage);
                try (PDPageContentStream cs = new PDPageContentStream(document, volPage)) {
                    float pageWidth = volPage.getMediaBox().getWidth();
                    float pageHeight = volPage.getMediaBox().getHeight();

                    String explanation = "Volatility shows how much the price fluctuates. " +
                            "Higher values mean more price swings. " +
                            "Day = 24h, Week = 7d, Month = 30d volatility (annualized). " +
                            "Used to assess risk and potential reward.";
                    cs.beginText();
                    cs.setFont(font, 11);
                    cs.newLineAtOffset(50, pageHeight - 50);
                    String[] words = explanation.split(" ");
                    StringBuilder line = new StringBuilder();
                    for (String word : words) {
                        if (line.length() + word.length() + 1 > 80) {
                            cs.showText(line.toString());
                            cs.newLineAtOffset(0, -15);
                            line = new StringBuilder(word);
                        } else {
                            if (line.length() > 0) line.append(" ");
                            line.append(word);
                        }
                    }
                    if (!line.isEmpty()) {
                        cs.showText(line.toString());
                    }
                    cs.endText();

                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(volChart, "PNG", baos);
                    PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, baos.toByteArray(), "image.png");

                    float imageWidth = pdImage.getWidth();
                    float imageHeight = pdImage.getHeight();
                    float scaleX = (pageWidth - 100) / imageWidth;
                    float scaleY = (pageHeight - 150) / imageHeight;
                    float scale = Math.min(scaleX, scaleY);
                    float scaledWidth = imageWidth * scale;
                    float scaledHeight = imageHeight * scale;
                    float x = (pageWidth - scaledWidth) / 2;
                    float y = 50;
                    cs.drawImage(pdImage, x, y, scaledWidth, scaledHeight);
                }
            }
        }
    }

    private void addStatsTableWithExplanation(PDDocument document, String symbol, List<Double> closes, PDType1Font font) throws IOException {
        if (closes.isEmpty()) return;
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            int y = 750;

            String periodText = "last " + daysBack + " days (" + closes.size() + " periods)";
            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, y);
            cs.showText("Basic Statistics for " + symbol + " (" + periodText + ")");
            cs.endText();
            y -= 30;

            double min = closes.stream().min(Double::compare).orElse(0.0);
            double max = closes.stream().max(Double::compare).orElse(0.0);
            double avg = closes.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            List<Double> sorted = closes.stream().sorted().toList();
            double median = sorted.size() % 2 == 0 ?
                    (sorted.get(sorted.size()/2 - 1) + sorted.get(sorted.size()/2)) / 2.0 :
                    sorted.get(sorted.size()/2);
            double variance = closes.stream().mapToDouble(c -> Math.pow(c - avg, 2)).average().orElse(0.0);
            double std = Math.sqrt(variance);
            double returnRate = (closes.getLast() - closes.getFirst()) / closes.getFirst();

            String[] labels = {
                    "Min: " + String.format("%.2f USD", min),
                    "Max: " + String.format("%.2f USD", max),
                    "Average (Mean): " + String.format("%.2f USD", avg),
                    "Median: " + String.format("%.2f USD", median),
                    "Std Deviation: " + String.format("%.4f", std),
                    "Return: " + String.format("%.4f%%", returnRate * 100)
            };
            String[] descriptions = {
                    "Lowest price during the period. Helps identify support levels for potential buying opportunities.",
                    "Highest price during the period. Helps identify resistance levels for potential selling points.",
                    "Typical price level. Useful for understanding the overall trend and fair value.",
                    "Middle value when sorted. Less affected by extremes, gives a more stable central tendency.",
                    "Measures spread from average. Higher = more volatile, indicating higher risk and potential reward.",
                    "Total change from first to last price. Positive = growth, negative = decline. Shows overall performance."
            };

            cs.setFont(font, 11);
            for (int i = 0; i < labels.length; i++) {
                String fullLine = labels[i] + " — " + descriptions[i];
                List<String> lines = splitLine(fullLine, 80);
                for (String line : lines) {
                    cs.beginText();
                    cs.newLineAtOffset(50, y);
                    cs.showText(line);
                    cs.endText();
                    y -= 16;
                    if (y < 50) break;
                }
                y -= 4;
                if (y < 50) break;
            }
        }
    }

    private List<String> splitLine(String text, int maxChars) {
        List<String> result = new ArrayList<>();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            if (line.length() + word.length() + 1 > maxChars) {
                result.add(line.toString());
                line = new StringBuilder(word);
            } else {
                if (line.length() > 0) line.append(" ");
                line.append(word);
            }
        }
        if (line.length() > 0) result.add(line.toString());
        return result;
    }

    private void addTextSection(PDDocument document, String title, String content, PDType1Font font) throws IOException {
        String normalized = content.replace("\r\n", "\n").replace("\r", "");

        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            int y = 750;
            cs.beginText();
            cs.setFont(font, 14);
            cs.newLineAtOffset(50, y);
            cs.showText(title);
            cs.endText();
            y -= 25;

            cs.setFont(font, 11);
            String[] lines = normalized.split("\n");
            for (String line : lines) {
                List<String> wrapped = splitLine(line, 80);
                for (String part : wrapped) {
                    cs.beginText();
                    cs.newLineAtOffset(50, y);
                    cs.showText(part);
                    cs.endText();
                    y -= 16;
                    if (y < 50) break;
                }
                if (y < 50) break;
            }
        }
    }

    private void addComparisonSection(PDDocument document, List<Asset> assets) throws IOException {
        if (assets.size() < 2) return;
        PDType1Font font = getFont();

        StringBuilder sb = new StringBuilder();
        sb.append("Market capitalization = total value of all coins in circulation. ");
        sb.append("It shows the overall size and importance of each cryptocurrency in the market.\n\n");
        for (Asset asset : assets) {
            if ("USDT".equals(asset.getSymbol())) continue;
            List<MarketCap> caps = storageService.getMarketCapForAsset(asset,
                    LocalDateTime.now(ZoneId.of("UTC")).minusDays(1),
                    LocalDateTime.now(ZoneId.of("UTC")));
            if (!caps.isEmpty()) {
                MarketCap lastCap = caps.getLast();
                sb.append(asset.getSymbol()).append(": ").append(String.format("%.2f", lastCap.getValue().doubleValue())).append(" USD\n");
            }
        }
        addTextSection(document, "Market Cap Comparison", sb.toString(), font);
    }

    private void addCorrelationSection(PDDocument document) throws IOException {
        PDType1Font font = getFont();
        List<CorrelationMetric> correlations = storageService.getLatestCorrelations();
        if (correlations.isEmpty()) return;

        StringBuilder sb = new StringBuilder();
        sb.append("Correlation shows how two assets move together.\n");
        sb.append("Pearson: linear relationship. Spearman: monotonic relationship.\n");
        sb.append("Values near 1 = strong positive, near -1 = strong negative.\n\n");
        for (CorrelationMetric corr : correlations) {
            String text = corr.getAsset1().getSymbol() + " - " + corr.getAsset2().getSymbol() +
                    " : Pearson = " + (corr.getPearsonCoef() != null ? String.format("%.4f", corr.getPearsonCoef()) : "N/A") +
                    ", Spearman = " + (corr.getSpearmanCoef() != null ? String.format("%.4f", corr.getSpearmanCoef()) : "N/A") + "\n";
            sb.append(text);
        }
        addTextSection(document, "Correlation Table & Heatmap", sb.toString(), font);

        Map<String, Map<String, Double>> matrix = new HashMap<>();
        for (CorrelationMetric corr : correlations) {
            String key1 = corr.getAsset1().getSymbol();
            String key2 = corr.getAsset2().getSymbol();
            Double pearson = corr.getPearsonCoef();
            if (pearson != null) {
                matrix.computeIfAbsent(key1, k -> new HashMap<>()).put(key2, pearson);
                matrix.computeIfAbsent(key2, k -> new HashMap<>()).put(key1, pearson);
            }
        }
        List<String> keys = matrix.keySet().stream().toList();
        for (String k : keys) {
            matrix.get(k).put(k, 1.0);
        }

        BufferedImage heatmap = chartGenerator.createCorrelationHeatmap(matrix);
        if (heatmap != null) {
            addImageToDocument(document, heatmap);
        }
    }

    private void addAnomaliesSection(PDDocument document) throws IOException {
        PDType1Font font = getFont();
        List<AnomalyEvent> anomalies = storageService.getLastAnomalies();
        if (anomalies.isEmpty()) {
            addTextSection(document, "Anomalies", "No anomalies detected.", font);
            return;
        }

        anomalies.sort((a1, a2) -> a2.getTimestamp().compareTo(a1.getTimestamp()));

        StringBuilder sb = new StringBuilder();
        sb.append("Anomalies are events where price or volume deviates significantly from normal.\n");
        sb.append("PRICE_SPIKE = sudden price change, VOLUME_SPIKE = sudden volume change.\n");
        sb.append("Severity: HIGH = high confidence, MEDIUM = medium confidence.\n\n");
        for (AnomalyEvent anomaly : anomalies) {
            String typeDesc = anomaly.getEventType().equals("PRICE_SPIKE") ? "Price spike" : "Volume spike";
            String severityDesc = switch (anomaly.getSeverity()) {
                case "HIGH" -> "High confidence";
                case "MEDIUM" -> "Medium confidence";
                default -> "Low confidence";
            };
            String line = formatDateTimeUser(anomaly.getTimestamp()) + " | " +
                    anomaly.getAsset().getSymbol() + " | " +
                    typeDesc + " | " +
                    severityDesc + " | " +
                    anomaly.getDescription() + "\n";
            sb.append(line);
        }
        addTextSection(document, "Detected Anomalies", sb.toString(), font);
    }

    private void addForecastSection(PDDocument document) throws IOException {
        PDType1Font font = getFont();
        List<Forecast> forecasts = storageService.getLatestForecasts();
        if (forecasts.isEmpty()) {
            addTextSection(document, "Forecasts", "No forecasts available.", font);
            return;
        }

        Map<String, List<Forecast>> byAsset = forecasts.stream()
                .filter(f -> !"USDT".equals(f.getAsset().getSymbol()))
                .collect(Collectors.groupingBy(f -> f.getAsset().getSymbol()));

        if (byAsset.isEmpty()) {
            addTextSection(document, "Forecasts", "No forecasts for BTC/ETH.", font);
            return;
        }

        Map<String, List<Forecast>> finalByAsset = new LinkedHashMap<>();

        for (Map.Entry<String, List<Forecast>> entry : byAsset.entrySet()) {
            String symbol = entry.getKey();
            List<Forecast> assetForecasts = entry.getValue();

            List<Forecast> linear = assetForecasts.stream()
                    .filter(f -> "LINEAR_REGRESSION".equals(f.getModelType()))
                    .collect(Collectors.toList());

            LocalDateTime maxLinearCreated = linear.stream()
                    .map(Forecast::getCreatedAt)
                    .max(LocalDateTime::compareTo)
                    .orElse(null);

            List<Forecast> latestLinear = linear.stream()
                    .filter(f -> f.getCreatedAt().equals(maxLinearCreated))
                    .sorted((f1, f2) -> f1.getForecastTimestamp().compareTo(f2.getForecastTimestamp()))
                    .collect(Collectors.toList());

            Map<String, Forecast> latestOthers = new LinkedHashMap<>();
            for (Forecast f : assetForecasts) {
                if (!"LINEAR_REGRESSION".equals(f.getModelType())) {
                    String key = f.getModelType();
                    Forecast existing = latestOthers.get(key);
                    if (existing == null || f.getCreatedAt().isAfter(existing.getCreatedAt())) {
                        latestOthers.put(key, f);
                    }
                }
            }

            List<Forecast> combined = new ArrayList<>();
            combined.addAll(latestLinear);
            combined.addAll(latestOthers.values());

            combined.sort((f1, f2) -> {
                if (f1.getModelType().equals("LINEAR_REGRESSION") && !f2.getModelType().equals("LINEAR_REGRESSION"))
                    return -1;
                if (!f1.getModelType().equals("LINEAR_REGRESSION") && f2.getModelType().equals("LINEAR_REGRESSION"))
                    return 1;
                if (f1.getModelType().equals("LINEAR_REGRESSION") && f2.getModelType().equals("LINEAR_REGRESSION")) {
                    return f1.getForecastTimestamp().compareTo(f2.getForecastTimestamp());
                }
                return 0;
            });

            finalByAsset.put(symbol, combined);
        }

        StringBuilder fullContent = new StringBuilder();
        fullContent.append("Forecasts are predictions based on historical data.\n");
        fullContent.append("LINEAR_REGRESSION: main forecast using linear regression.\n");
        fullContent.append("SMA: Simple Moving Average (reference value).\n");
        fullContent.append("EMA: Exponential Moving Average (reference value).\n\n");

        for (Map.Entry<String, List<Forecast>> entry : finalByAsset.entrySet()) {
            String symbol = entry.getKey();
            List<Forecast> list = entry.getValue();

            fullContent.append("Forecasts for ").append(symbol).append(":\n");
            fullContent.append("Model | Price (USD) | Volume | Forecast date\n");
            for (Forecast f : list) {
                String label;
                if (f.getModelType().equals("LINEAR_REGRESSION")) {
                    long hoursDiff = java.time.Duration.between(LocalDateTime.now(ZoneId.of("UTC")), f.getForecastTimestamp()).toHours();
                    label = hoursDiff <= 2 ? "1h forecast" : "1d forecast";
                } else {
                    label = f.getModelType();
                }
                String line = String.format("%-12s | %-14.8f | %-14.8f | %s\n",
                        label,
                        f.getPriceForecast() != null ? f.getPriceForecast().doubleValue() : 0.0,
                        f.getVolumeForecast() != null ? f.getVolumeForecast().doubleValue() : 0.0,
                        formatDateTimeUser(f.getForecastTimestamp())
                );
                fullContent.append(line);
            }
            fullContent.append("\n");
        }

        addTextSection(document, "Forecasts", fullContent.toString(), font);

        for (Map.Entry<String, List<Forecast>> entry : finalByAsset.entrySet()) {
            String symbol = entry.getKey();
            List<Forecast> linearForecasts = entry.getValue().stream()
                    .filter(f -> "LINEAR_REGRESSION".equals(f.getModelType()))
                    .sorted((f1, f2) -> f1.getForecastTimestamp().compareTo(f2.getForecastTimestamp()))
                    .collect(Collectors.toList());

            if (linearForecasts.size() >= 2) {
                TradingPair pair = storageService.findTradingPairBySymbol(symbol + "USDT").orElse(null);
                if (pair != null) {
                    LocalDateTime from = LocalDateTime.now(ZoneId.of("UTC")).minusDays(daysBack);
                    List<Ohlcv> history = storageService.getOhlcvForPairBetween(pair, from, LocalDateTime.now(ZoneId.of("UTC")));
                    if (!history.isEmpty()) {
                        List<LocalDateTime> histTimestamps = history.stream().map(Ohlcv::getTimestamp).collect(Collectors.toList());
                        List<Double> histPrices = history.stream().map(o -> o.getClose().doubleValue()).collect(Collectors.toList());
                        List<LocalDateTime> forecastTimestamps = linearForecasts.stream().map(Forecast::getForecastTimestamp).collect(Collectors.toList());
                        List<Double> forecastPrices = linearForecasts.stream().map(f -> f.getPriceForecast().doubleValue()).collect(Collectors.toList());

                        BufferedImage forecastChart = chartGenerator.createForecastChartWithPoints(
                                symbol + " - Price Forecast (Linear Regression)",
                                histTimestamps, histPrices,
                                forecastTimestamps, forecastPrices,
                                "1h", "1d"
                        );
                        addImageToDocument(document, forecastChart);
                    }
                }
            }
        }
    }

    private void addRankingsSection(PDDocument document) throws IOException {
        PDType1Font font = getFont();
        String text = rankingService.getRankingsText();
        addTextSection(document, "Asset Rankings", text, font);
    }

    private void addImageToDocument(PDDocument document, BufferedImage image) throws IOException {
        if (image == null) return;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, baos.toByteArray(), "image.png");

        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);

        try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
            float pageWidth = page.getMediaBox().getWidth();
            float pageHeight = page.getMediaBox().getHeight();
            float imageWidth = pdImage.getWidth();
            float imageHeight = pdImage.getHeight();

            float scaleX = (pageWidth - 100) / imageWidth;
            float scaleY = (pageHeight - 100) / imageHeight;
            float scale = Math.min(scaleX, scaleY);
            float scaledWidth = imageWidth * scale;
            float scaledHeight = imageHeight * scale;

            float x = (pageWidth - scaledWidth) / 2;
            float y = (pageHeight - scaledHeight) / 2;

            cs.drawImage(pdImage, x, y, scaledWidth, scaledHeight);
        }
    }
}