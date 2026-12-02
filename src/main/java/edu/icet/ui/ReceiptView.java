package edu.icet.ui;

import edu.icet.model.Transaction;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.print.PrinterJob;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;

import static edu.icet.ui.Workspace.Page.HISTORY;

final class ReceiptView {
    private ReceiptView() {}

    static VBox history(Workspace app) {
        var table = Ui.<Transaction>table("No transactions match these filters.");
        table.getColumns().setAll(List.of(Ui.column("Reference", 93, Transaction::reference),
                Ui.column("Type", 85, row -> row.kind() == Transaction.Kind.SALE ? "Sale" : "Delivery"),
                Ui.column("Date", 158, Transaction::time, time -> time.format(Ui.TIME)),
                Ui.column("Customer / supplier", 173, Transaction::contact),
                Ui.column("Items", 62, row -> row.lines().size()),
                Ui.column("Total", 100, Transaction::total, Ui::money)));
        var search = Ui.input("Search reference, customer or supplier");
        search.setPrefWidth(300);
        var filter = new ComboBox<>(FXCollections.observableArrayList("All transactions", "Sales", "Deliveries"));
        filter.setValue("All transactions");
        var count = Ui.label("", "muted");
        Runnable refresh = () -> {
            var rows = app.service.data().transactions().stream().filter(row ->
                    CatalogView.matches(search.getText(), row.reference(), row.contact()) && switch (filter.getValue()) {
                        case "Sales" -> row.kind() == Transaction.Kind.SALE;
                        case "Deliveries" -> row.kind() == Transaction.Kind.DELIVERY;
                        default -> true;
                    }).sorted(Comparator.comparingInt(Transaction::id).reversed()).toList();
            table.getItems().setAll(rows);
            count.setText(rows.size() + (rows.size() == 1 ? " transaction" : " transactions"));
        };
        var open = Ui.button("View transaction", "secondary", () -> show(app, table.getSelectionModel().getSelectedItem()));
        open.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        CatalogView.onOpen(table, open::fire);
        search.textProperty().addListener((o, before, after) -> refresh.run());
        filter.valueProperty().addListener((o, before, after) -> refresh.run());
        var panel = Ui.panel(12, Ui.row(9, search, filter, Ui.spacer(), count), table,
                Ui.row(8, Ui.label("Select a transaction to view, save or print it.", "muted"), Ui.spacer(), open));
        javafx.scene.layout.VBox.setVgrow(panel, javafx.scene.layout.Priority.ALWAYS);
        var page = Workspace.page(HISTORY);
        page.getChildren().add(panel);
        refresh.run();
        return page;
    }

    static void show(Workspace app, Transaction transaction) {
        boolean sale = transaction.kind() == Transaction.Kind.SALE;
        var columns = Ui.<Transaction.Line>table("No items.");
        columns.setFixedCellSize(39);
        columns.setPrefHeight(43 + 39 * Math.min(transaction.lines().size(), 5));
        columns.getColumns().setAll(List.of(Ui.column("Medicine", 142, Transaction.Line::name),
                Ui.column("Batch", 70, Transaction.Line::batch),
                Ui.column("Qty", 43, Transaction.Line::quantity),
                Ui.column("Unit price", 78, Transaction.Line::unitPrice, Ui::money),
                Ui.column("Amount", 82, Transaction.Line::total, Ui::money)));
        columns.getItems().setAll(transaction.lines());
        var meta = Ui.label(transaction.time().format(Ui.TIME) + "  /  " + transaction.contact()
                + (sale ? "  /  " + transaction.payment() : ""), "muted");
        meta.setWrapText(true);
        var error = Ui.label("", "error-text");
        error.setWrapText(true);
        var content = new VBox(9, meta, columns,
                Ui.row(8, Ui.label("Subtotal", "muted"), Ui.spacer(), Ui.label(Ui.money(transaction.subtotal()), "total-value")));
        if (sale) {
            content.getChildren().add(Ui.row(8, Ui.label("Discount", "muted"), Ui.spacer(),
                    Ui.label(Ui.money(transaction.discount()), "total-value")));
        }
        var total = Ui.row(8, Ui.label("Total", "field-label"), Ui.spacer(), Ui.label(Ui.money(transaction.total()), "grand-total"));
        total.getStyleClass().add("receipt-total-row");
        content.getChildren().addAll(total, error);
        var export = new ButtonType("Save text", ButtonBar.ButtonData.LEFT);
        var print = new ButtonType("Print", ButtonBar.ButtonData.LEFT);
        var dialog = Ui.dialog(app.stage, (sale ? "Sales receipt " : "Delivery note ") + transaction.reference(),
                content, export, print, ButtonType.CLOSE);
        var pane = dialog.getDialogPane();
        pane.lookupButton(export).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();
            var chooser = new FileChooser();
            chooser.setTitle("Save " + transaction.reference());
            chooser.setInitialFileName("PharmaSync-" + transaction.reference() + ".txt");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text file", "*.txt"));
            var file = chooser.showSaveDialog(pane.getScene().getWindow());
            if (file != null) {
                try {
                    Files.writeString(file.toPath(), receiptText(transaction), StandardCharsets.UTF_8);
                    error.setText("");
                    app.status("Saved " + file.getName());
                } catch (IOException e) {
                    error.setText("Could not save the receipt. Choose another location.");
                }
            }
        });
        pane.lookupButton(print).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();
            var job = PrinterJob.createPrinterJob();
            if (job == null) {
                error.setText("No printer is available. Save the receipt as text instead.");
                return;
            }
            if (!job.showPrintDialog(pane.getScene().getWindow())) {
                job.cancelJob();
                return;
            }
            if (printReceipt(job, transaction) && job.endJob()) {
                error.setText("");
                app.status("Receipt sent to the printer");
            } else {
                job.cancelJob();
                error.setText("Printing failed. Try again or save the receipt as text.");
            }
        });
        dialog.showAndWait();
    }

    private static boolean printReceipt(PrinterJob job, Transaction transaction) {
        var layout = job.getJobSettings().getPageLayout();
        int linesPerPage = Math.max(1, (int) ((layout.getPrintableHeight() - 12) / 13));
        var lines = receiptText(transaction).lines().toList();
        for (int start = 0; start < lines.size(); start += linesPerPage) {
            String contents = String.join("\n", lines.subList(start, Math.min(lines.size(), start + linesPerPage)));
            var text = new Text(contents);
            text.setFont(Font.font("Monospaced", 9));
            text.setWrappingWidth(layout.getPrintableWidth() - 12);
            var page = new VBox(text);
            page.setPadding(new Insets(4, 6, 4, 6));
            if (!job.printPage(page)) return false;
        }
        return true;
    }

    private static String receiptText(Transaction transaction) {
        boolean sale = transaction.kind() == Transaction.Kind.SALE;
        var text = new StringBuilder("PharmaSync Pharmacy Desk\n")
                .append(sale ? "Sales receipt " : "Delivery note ").append(transaction.reference()).append('\n')
                .append(transaction.time().format(Ui.TIME)).append('\n')
                .append(sale ? "Customer: " : "Supplier: ").append(transaction.contact()).append('\n')
                .append("Recorded by: ").append(transaction.operator()).append('\n');
        if (sale) text.append("Payment: ").append(transaction.payment()).append('\n');
        text.append('\n');
        for (var line : transaction.lines()) {
            text.append(line.name()).append(" (").append(line.batch()).append(")\n")
                    .append("  ").append(line.quantity()).append(" × ").append(Ui.money(line.unitPrice()))
                    .append(" = ").append(Ui.money(line.total())).append('\n');
        }
        text.append("\nSubtotal: ").append(Ui.money(transaction.subtotal())).append('\n');
        if (sale) text.append("Discount: ").append(Ui.money(transaction.discount())).append('\n');
        return text.append("Total: ").append(Ui.money(transaction.total())).append('\n').toString();
    }
}
