package com.orlovvl.cryptoanalyzer.visualization;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.time.Minute;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.springframework.stereotype.Component;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

@Component
public class ChartGenerator {

    private static final int CHART_WIDTH = 600;
    private static final int CHART_HEIGHT = 400;

    private TimeSeries buildTimeSeries(String title, List<LocalDateTime> timestamps, List<Double> values) {
        TimeSeries series = new TimeSeries(title);
        for (int i = 0; i < timestamps.size(); i++) {
            LocalDateTime ldt = timestamps.get(i);
            ZonedDateTime zdt = ldt.atZone(ZoneOffset.UTC);
            Minute minute = new Minute(zdt.toLocalDateTime().getMinute(),
                    zdt.toLocalDateTime().getHour(),
                    zdt.toLocalDateTime().getDayOfMonth(),
                    zdt.toLocalDateTime().getMonthValue(),
                    zdt.toLocalDateTime().getYear());
            series.add(minute, values.get(i));
        }
        return series;
    }

    public BufferedImage createPriceChart(String title,
                                          List<LocalDateTime> timestamps,
                                          List<Double> prices,
                                          String xLabel,
                                          String yLabel) {
        TimeSeries series = buildTimeSeries(title, timestamps, prices);
        TimeSeriesCollection dataset = new TimeSeriesCollection(series);

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                title,
                xLabel,
                yLabel,
                dataset,
                true,
                true,
                false
        );

        chart.setBackgroundPaint(Color.WHITE);
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(new Color(240, 240, 240));
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);

        if (plot.getDomainAxis() instanceof DateAxis dateAxis) {
            dateAxis.setDateFormatOverride(new java.text.SimpleDateFormat("dd.MM HH:mm"));
        }

        return chart.createBufferedImage(CHART_WIDTH, CHART_HEIGHT);
    }

    public BufferedImage createVolatilityChart(String title,
                                               List<String> periodLabels,
                                               List<Double> values,
                                               String xLabel,
                                               String yLabel) {
        XYSeries series = new XYSeries("Волатильность, %");
        for (int i = 0; i < periodLabels.size(); i++) {
            series.add(i, values.get(i));
        }

        XYSeriesCollection dataset = new XYSeriesCollection(series);
        JFreeChart chart = ChartFactory.createXYBarChart(
                title,
                xLabel,
                false,
                yLabel,
                dataset,
                org.jfree.chart.plot.PlotOrientation.VERTICAL,
                true,
                true,
                false
        );

        chart.setBackgroundPaint(Color.WHITE);
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(new Color(240, 240, 240));

        return chart.createBufferedImage(CHART_WIDTH, CHART_HEIGHT);
    }

    public BufferedImage createCorrelationHeatmap(Map<String, Map<String, Double>> correlationMatrix) {
        int size = correlationMatrix.size();
        if (size == 0) return null;

        int cellSize = 80;
        int imageWidth = size * cellSize + 100;
        int imageHeight = size * cellSize + 100;
        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, imageWidth, imageHeight);

        List<String> keys = correlationMatrix.keySet().stream().toList();

        for (int i = 0; i < size; i++) {
            String rowKey = keys.get(i);
            Map<String, Double> row = correlationMatrix.get(rowKey);
            for (int j = 0; j < size; j++) {
                String colKey = keys.get(j);
                Double value = row.getOrDefault(colKey, 0.0);

                float hue;
                if (value >= 0) {
                    hue = 0.33f - (float) (value * 0.33f);
                } else {
                    hue = 0.0f - (float) (value * 0.33f);
                }
                float saturation = (float) Math.min(1.0, Math.abs(value));
                float brightness = 0.9f;
                Color color = Color.getHSBColor(hue, saturation, brightness);
                g2d.setColor(color);

                int x = j * cellSize + 50;
                int y = i * cellSize + 50;
                g2d.fillRect(x, y, cellSize, cellSize);

                g2d.setColor(Color.BLACK);
                g2d.drawRect(x, y, cellSize, cellSize);

                g2d.setColor(Color.BLACK);
                g2d.setFont(new Font("Arial", Font.BOLD, 12));
                String text = String.format("%.2f", value);
                FontMetrics fm = g2d.getFontMetrics();
                int textX = x + (cellSize - fm.stringWidth(text)) / 2;
                int textY = y + (cellSize + fm.getHeight()) / 2 - 4;
                g2d.drawString(text, textX, textY);
            }
        }

        g2d.setColor(Color.BLACK);
        g2d.setFont(new Font("Arial", Font.BOLD, 12));
        for (int i = 0; i < size; i++) {
            g2d.drawString(keys.get(i), 10, i * cellSize + 50 + cellSize / 2 + 4);
        }
        for (int j = 0; j < size; j++) {
            g2d.drawString(keys.get(j), j * cellSize + 50 + cellSize / 2 - 10, 30);
        }

        g2d.dispose();
        return image;
    }

    // Старый метод для совместимости (линия)
    public BufferedImage createForecastChart(String title,
                                             List<LocalDateTime> historyTimestamps,
                                             List<Double> historyPrices,
                                             List<LocalDateTime> forecastTimestamps,
                                             List<Double> forecastPrices) {
        return createForecastChartWithPoints(title, historyTimestamps, historyPrices,
                forecastTimestamps, forecastPrices, "1h", "1d");
    }

    // Новый метод с точками вместо линии
    public BufferedImage createForecastChartWithPoints(String title,
                                                       List<LocalDateTime> historyTimestamps,
                                                       List<Double> historyPrices,
                                                       List<LocalDateTime> forecastTimestamps,
                                                       List<Double> forecastPrices,
                                                       String label1,
                                                       String label2) {
        TimeSeries historySeries = buildTimeSeries("History", historyTimestamps, historyPrices);

        TimeSeriesCollection dataset = new TimeSeriesCollection();
        dataset.addSeries(historySeries);

        // Добавляем точки прогноза как отдельные серии
        if (forecastTimestamps.size() >= 1) {
            TimeSeries forecastSeries1 = new TimeSeries(label1);
            ZonedDateTime zdt = forecastTimestamps.get(0).atZone(ZoneOffset.UTC);
            Minute minute = new Minute(zdt.toLocalDateTime().getMinute(),
                    zdt.toLocalDateTime().getHour(),
                    zdt.toLocalDateTime().getDayOfMonth(),
                    zdt.toLocalDateTime().getMonthValue(),
                    zdt.toLocalDateTime().getYear());
            forecastSeries1.add(minute, forecastPrices.get(0));
            dataset.addSeries(forecastSeries1);
        }

        if (forecastTimestamps.size() >= 2) {
            TimeSeries forecastSeries2 = new TimeSeries(label2);
            ZonedDateTime zdt = forecastTimestamps.get(1).atZone(ZoneOffset.UTC);
            Minute minute = new Minute(zdt.toLocalDateTime().getMinute(),
                    zdt.toLocalDateTime().getHour(),
                    zdt.toLocalDateTime().getDayOfMonth(),
                    zdt.toLocalDateTime().getMonthValue(),
                    zdt.toLocalDateTime().getYear());
            forecastSeries2.add(minute, forecastPrices.get(1));
            dataset.addSeries(forecastSeries2);
        }

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                title,
                "Time",
                "Price (USD)",
                dataset,
                true,
                true,
                false
        );

        chart.setBackgroundPaint(Color.WHITE);
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(new Color(240, 240, 240));

        if (plot.getDomainAxis() instanceof DateAxis dateAxis) {
            dateAxis.setDateFormatOverride(new java.text.SimpleDateFormat("dd.MM HH:mm"));
        }

        // Настраиваем рендерер для отображения точек
        XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer();
        // Для исторических данных — линия
        renderer.setSeriesLinesVisible(0, true);
        renderer.setSeriesShapesVisible(0, false);
        // Для прогнозов — только точки (крупные)
        for (int i = 1; i < dataset.getSeriesCount(); i++) {
            renderer.setSeriesLinesVisible(i, false);
            renderer.setSeriesShapesVisible(i, true);
            renderer.setSeriesShape(i, new Ellipse2D.Double(-6, -6, 12, 12));
            renderer.setSeriesPaint(i, i == 1 ? Color.RED : Color.BLUE);
        }
        plot.setRenderer(renderer);

        return chart.createBufferedImage(CHART_WIDTH, CHART_HEIGHT);
    }
}