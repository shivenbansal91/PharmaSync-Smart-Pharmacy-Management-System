package edu.icet.ui;

import edu.icet.model.StockBatch;
import edu.icet.model.Transaction;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static edu.icet.ui.Workspace.Page.*;

final class DashboardView {
    private DashboardView() {}

    static javafx.scene.control.ScrollPane create(Workspace app) {
        var data = app.service.data();
        var today = app.service.today();
        var sales = data.transactions().stream().filter(row -> row.kind() == Transaction.Kind.SALE).toList();
        var todaysSales = sales.stream().filter(row -> row.time().toLocalDate().equals(today)).toList();
        long low = data.stock().stream().filter(row -> !row.expired(today) && row.low()).count();
        long expiring = data.stock().stream().filter(row -> row.expiring(today)).count();
        var page = Workspace.page(OVERVIEW);
        var title = Ui.label("Pharmacy at a glance", "hero-title");
        var action = Ui.button("Start a sale", "hero-primary", () -> app.go(CHECKOUT));
        action.setGraphic(Ui.graphic("plus"));
        var actions = Ui.row(10, action);
        if (app.manager()) {
            actions.getChildren().add(Ui.button("Receive stock", "hero-secondary", () -> app.go(RECEIVING)));
        }
        var heroBody = new VBox(11, title,
                Ui.label("Check what needs attention before opening the counter.", "hero-caption"), actions);
        Ui.inset(actions, 5);
        var hero = Ui.row(10, heroBody, Ui.spacer(), stockIllustration());
        hero.getStyleClass().add("hero");

        var metrics = Ui.row(0,
                metric("Stock batches", Integer.toString(data.stock().size()), "View inventory", "", () -> app.showStock("All batches")),
                metric("Low stock", Long.toString(low), "At or below reorder level", "attention-value", () -> app.showStock("Low stock")),
                metric("Expiring soon", Long.toString(expiring), "Within the next 30 days", "attention-value", () -> app.showStock("Expiring soon")),
                metric("Sales today", Ui.money(total(todaysSales)), todaysSales.size() + " receipts", "sales-value", () -> app.go(HISTORY)));
        metrics.getStyleClass().add("metrics");

        var chart = salesChart(sales, today);
        var alerts = alerts(app, data.stock(), today);
        HBox.setHgrow(chart, Priority.ALWAYS);
        alerts.setPrefWidth(345);
        alerts.setMinWidth(285);
        var lower = new HBox(15, chart, alerts);
        page.getChildren().addAll(hero, metrics, lower);
        return Ui.scroll(page);
    }

    private static VBox metric(String name, String value, String hint, String valueStyle, Runnable open) {
        var number = Ui.label(value, "metric-value");
        if (!valueStyle.isEmpty()) {
            number.getStyleClass().add(valueStyle);
        }
        var link = Ui.button(hint, "metric-link", open);
        var box = new VBox(3, Ui.label(name, "metric-label"), number, link);
        box.getStyleClass().add("metric");
        box.setMaxWidth(Double.MAX_VALUE);
        box.setPrefWidth(220);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static VBox alerts(Workspace app, List<StockBatch> stock, LocalDate today) {
        var heading = Ui.row(8, Ui.label("Stock watch", "section-title"), Ui.spacer(),
                Ui.button("View inventory", "text-button", () -> app.showStock("Needs attention")));
        var panel = Ui.panel(4, heading, Ui.label("Batches to check next", "muted"));
        var batches = stock.stream().filter(b -> b.expired(today) || b.expiring(today) || b.low())
                .sorted(Comparator.comparingInt((StockBatch b) -> b.expired(today) ? 0 : b.expiring(today) ? 1 : 2)
                        .thenComparing(StockBatch::expiry)).limit(4).toList();
        if (batches.isEmpty()) {
            panel.getChildren().add(Ui.label("No batches need attention.", "empty-note"));
        }
        for (StockBatch batch : batches) {
            String status = CatalogView.status(batch, today);
            var name = Ui.label(batch.name(), "watch-name");
            name.setMaxWidth(184);
            var detail = Ui.label(batch.batch() + "  /  " + (batch.expired(today) || batch.expiring(today)
                    ? batch.expiry().format(Ui.DATE) : batch.quantity() + " units left"), "watch-detail");
            var row = Ui.row(4, new VBox(2, name, detail), Ui.spacer(), CatalogView.badge(status));
            row.getStyleClass().add("watch-row");
            panel.getChildren().add(row);
        }
        return panel;
    }

    private static VBox salesChart(List<Transaction> sales, LocalDate today) {
        var amounts = today.minusDays(6).datesUntil(today.plusDays(1)).map(day ->
                total(sales.stream().filter(row -> row.time().toLocalDate().equals(day)).toList())).toList();
        double max = Math.max(1, amounts.stream().mapToDouble(BigDecimal::doubleValue).max().orElse(0));
        var plot = new HBox(10);
        plot.setAlignment(Pos.BOTTOM_CENTER);
        plot.getStyleClass().add("plot");
        for (int i = 0; i < amounts.size(); i++) {
            BigDecimal amount = amounts.get(i);
            boolean current = i == amounts.size() - 1;
            var area = new StackPane();
            area.setPrefHeight(126);
            var bar = new Region();
            double height = amount.signum() == 0 ? 2 : Math.max(6, 91 * amount.doubleValue() / max);
            bar.setMinHeight(height);
            bar.setMaxHeight(height);
            bar.setMaxWidth(41);
            bar.getStyleClass().add(current ? "bar-today" : "bar-previous");
            var value = Ui.label(amount.signum() == 0 ? "" : Ui.money(amount), "chart-value");
            var barAndValue = new VBox(5, value, bar);
            barAndValue.setAlignment(Pos.BOTTOM_CENTER);
            area.getChildren().add(barAndValue);
            var day = today.minusDays(6L - i).getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            var column = new VBox(7, area, Ui.label(day, current ? "chart-today" : "chart-day"));
            column.setAlignment(Pos.BOTTOM_CENTER);
            column.setPrefWidth(72);
            column.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(column, Priority.ALWAYS);
            plot.getChildren().add(column);
        }
        var periodTotal = amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var panel = Ui.panel(3,
                Ui.row(10, Ui.label("Sales activity", "section-title"), Ui.spacer(),
                        Ui.label(Ui.money(periodTotal), "chart-total")),
                Ui.label("Last 7 days", "muted"), plot);
        panel.setMinWidth(365);
        return panel;
    }

    private static BigDecimal total(List<Transaction> sales) {
        return sales.stream().map(Transaction::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Canvas stockIllustration() {
        var canvas = new Canvas(230, 128);
        var pen = canvas.getGraphicsContext2D();
        pen.setStroke(Color.web("#6d9c9e", 0.40));
        pen.setLineWidth(1);
        for (int x = 10; x <= 225; x += 15) {
            for (int y = 8; y <= 120; y += 15) {
                pen.strokeLine(x, y, x + 1, y);
            }
        }
        pen.setFill(Color.web("#32666b"));
        pen.fillRoundRect(14, 93, 203, 25, 8, 8);
        pen.setStroke(Color.web("#6da9a6"));
        pen.strokeRoundRect(14, 93, 203, 25, 8, 8);
        pen.strokeLine(30, 102, 201, 102);
        pen.setFill(Color.web("#b9e0d7"));
        pen.fillRoundRect(39, 30, 49, 63, 5, 5);
        pen.setFill(Color.web("#d9efea"));
        pen.fillRoundRect(43, 23, 41, 13, 3, 3);
        pen.setFill(Color.web("#367c76"));
        pen.fillRect(39, 51, 49, 25);
        pen.setStroke(Color.web("#e4f5ee"));
        pen.setLineWidth(2);
        pen.strokeLine(64, 57, 64, 70);
        pen.strokeLine(57, 63.5, 71, 63.5);
        pen.setFill(Color.web("#79b7ac"));
        pen.fillRoundRect(101, 44, 62, 49, 5, 5);
        pen.setFill(Color.web("#e1f3ec"));
        pen.fillRect(101, 52, 62, 12);
        pen.setFill(Color.web("#37766f"));
        pen.fillRect(111, 74, 25, 3);
        pen.fillRect(111, 81, 17, 2);
        pen.save();
        pen.translate(183, 67);
        pen.rotate(32);
        pen.setFill(Color.web("#e8bf87"));
        pen.fillRoundRect(-9, -25, 18, 50, 18, 18);
        pen.setFill(Color.web("#f8e2bc"));
        pen.fillRoundRect(-9, -25, 18, 25, 15, 15);
        pen.restore();
        return canvas;
    }
}
