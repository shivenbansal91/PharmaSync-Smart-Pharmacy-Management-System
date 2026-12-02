package edu.icet.ui;

import edu.icet.model.Contact;
import edu.icet.model.StockBatch;
import edu.icet.service.PharmacyService.Directory;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

import static edu.icet.ui.Workspace.Page.*;

final class CatalogView {
    private CatalogView() {}

    static VBox inventory(Workspace app, String initialFilter) {
        var today = app.service.today();
        var table = Ui.<StockBatch>table("No stock batches match these filters.");
        var statusColumn = Ui.column("Status", 110, (StockBatch b) -> status(b, today));
        statusColumn.setCellFactory(ignored -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                setGraphic(empty || status == null ? null : badge(status));
            }
        });
        table.getColumns().setAll(List.of(
                Ui.column("Medicine", 183, StockBatch::name),
                Ui.column("Category", 110, StockBatch::category),
                Ui.column("Batch", 81, StockBatch::batch),
                Ui.column("Expiry date", 105, StockBatch::expiry, date -> date.format(Ui.DATE)),
                Ui.column("Units", 58, StockBatch::quantity),
                Ui.column("Retail price", 90, StockBatch::price, Ui::money), statusColumn));
        var query = Ui.input("Search medicine, batch or category");
        query.setPrefWidth(285);
        var filter = new ComboBox<>(FXCollections.observableArrayList(
                "All batches", "Needs attention", "Low stock", "Expiring soon", "Expired", "In stock"));
        filter.setValue(initialFilter);
        var count = Ui.label("", "muted");
        Runnable refresh = () -> {
            var rows = app.service.data().stock().stream().filter(batch ->
                    matches(query.getText(), batch.name(), batch.batch(), batch.category())
                            && matchesStockFilter(batch, today, filter.getValue())).toList();
            table.getItems().setAll(rows);
            count.setText(rows.size() + " of " + app.service.data().stock().size() + " batches");
        };
        query.textProperty().addListener((o, before, after) -> refresh.run());
        filter.valueProperty().addListener((o, before, after) -> refresh.run());
        var toolbar = Ui.row(10, query, filter, Ui.spacer(), count);
        var footer = Ui.row(8, Ui.label(app.manager() ? "Select a batch to edit or remove it." : "Stock and expiry details", "muted"), Ui.spacer());
        var page = Workspace.page(INVENTORY);
        if (app.manager()) {
            var add = Ui.button("Add batch", "primary", () -> batchEditor(app, null, refresh));
            add.setGraphic(Ui.graphic("plus"));
            ((HBox) page.getChildren().getFirst()).getChildren().add(add);
            var edit = Ui.button("Edit batch", "secondary",
                    () -> batchEditor(app, table.getSelectionModel().getSelectedItem(), refresh));
            edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
            var remove = Ui.button("Remove", "quiet-danger", () -> {
                StockBatch batch = table.getSelectionModel().getSelectedItem();
                if (Ui.confirm(app.stage, "Remove stock batch?", batch.name() + " / " + batch.batch()
                        + " will be removed from inventory. Existing transactions will be kept.")) {
                    change(app, () -> app.service.removeBatch(batch.id()), refresh, "Batch removed");
                }
            });
            remove.disableProperty().bind(edit.disableProperty());
            footer.getChildren().addAll(edit, remove);
            onOpen(table, edit::fire);
        }
        var panel = Ui.panel(12, toolbar, table, footer);
        VBox.setVgrow(panel, Priority.ALWAYS);
        page.getChildren().add(panel);
        refresh.run();
        return page;
    }

    static VBox directory(Workspace app, Directory type) {
        boolean suppliers = type == Directory.SUPPLIERS;
        String person = suppliers ? "supplier" : "customer";
        var query = Ui.input("Search name, phone or email");
        query.setPrefWidth(285);
        var count = Ui.label("", "muted");
        var table = Ui.<Contact>table("No " + person + " records match your search.");
        table.getColumns().setAll(List.of(Ui.column("Name", 190, Contact::name),
                Ui.column("Phone", 139, Contact::phone), Ui.column("Email", 210, Contact::email),
                Ui.column("Address", 190, Contact::address)));
        Runnable refresh = () -> {
            var rows = app.service.contacts(type).stream().filter(contact ->
                    matches(query.getText(), contact.name(), contact.phone(), contact.email())).toList();
            table.getItems().setAll(rows);
            count.setText(rows.size() + (rows.size() == 1 ? " record" : " records"));
        };
        query.textProperty().addListener((o, before, after) -> refresh.run());
        var add = Ui.button("Add " + person, "primary", () -> contactEditor(app, type, null, refresh));
        add.setGraphic(Ui.graphic("plus"));
        var edit = Ui.button("Edit " + person, "secondary",
                () -> contactEditor(app, type, table.getSelectionModel().getSelectedItem(), refresh));
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        var remove = Ui.button("Remove", "quiet-danger", () -> {
            var contact = table.getSelectionModel().getSelectedItem();
            if (Ui.confirm(app.stage, "Remove " + person + "?", contact.name()
                    + " will be removed from the directory. Existing transactions will be kept.")) {
                change(app, () -> app.service.removeContact(type, contact.id()), refresh, "Contact removed");
            }
        });
        remove.disableProperty().bind(edit.disableProperty());
        onOpen(table, edit::fire);
        var footer = Ui.row(8, Ui.label("Select a record to make changes.", "muted"), Ui.spacer(), edit, remove);
        var panel = Ui.panel(12, Ui.row(10, query, Ui.spacer(), count), table, footer);
        VBox.setVgrow(panel, Priority.ALWAYS);
        var page = Workspace.page(suppliers ? SUPPLIERS : CUSTOMERS, add);
        page.getChildren().add(panel);
        refresh.run();
        return page;
    }

    private static void batchEditor(Workspace app, StockBatch existing, Runnable refresh) {
        if (app.service.data().suppliers().isEmpty()) {
            app.status("Add a supplier before creating a stock batch.");
            return;
        }
        var name = Ui.input("e.g. Saline Nasal Spray");
        var category = Ui.input("e.g. Cold care");
        var number = Ui.input("e.g. SN-413");
        var expiry = new DatePicker();
        expiry.setEditable(false);
        var stock = Ui.input("0");
        var reorder = Ui.input("10");
        var price = Ui.input("0.00");
        var supplier = new ComboBox<>(FXCollections.observableArrayList(app.service.data().suppliers()));
        supplier.setPromptText("Select supplier");
        stock.setText("0");
        reorder.setText("10");
        if (existing != null) {
            name.setText(existing.name());
            category.setText(existing.category());
            number.setText(existing.batch());
            expiry.setValue(existing.expiry());
            stock.setText(Integer.toString(existing.quantity()));
            reorder.setText(Integer.toString(existing.reorderLevel()));
            price.setText(existing.price().toPlainString());
            supplier.getItems().stream().filter(s -> s.id() == existing.supplierId()).findFirst().ifPresent(supplier::setValue);
        }
        var fields = Ui.form();
        fields.add(Ui.field("Medicine name", name), 0, 0, 2, 1);
        fields.addRow(1, Ui.field("Category", category), Ui.field("Batch number", number));
        fields.addRow(2, Ui.field("Expiry date", expiry), Ui.field("Supplier", supplier));
        fields.addRow(3, Ui.field("Units in stock", stock), Ui.field("Reorder level", reorder));
        fields.add(Ui.field("Retail price (₹)", price), 0, 4);
        Ui.editor(app.stage, existing == null ? "Add stock batch" : "Edit stock batch", fields, () -> {
            if (supplier.getValue() == null) {
                throw new IllegalArgumentException("Select a supplier.");
            }
            app.service.saveBatch(new StockBatch(existing == null ? 0 : existing.id(),
                    name.getText(), category.getText(), number.getText(), expiry.getValue(),
                    Ui.integer(stock.getText(), "Units in stock"), Ui.integer(reorder.getText(), "Reorder level"),
                    Ui.decimal(price.getText(), "retail price"), supplier.getValue().id()));
            refresh.run();
            app.status(existing == null ? "Stock batch added" : "Stock batch updated");
        });
    }

    private static void contactEditor(Workspace app, Directory type, Contact existing, Runnable refresh) {
        String person = type == Directory.SUPPLIERS ? "supplier" : "customer";
        var name = Ui.input("Name");
        var phone = Ui.input("Optional");
        var email = Ui.input("Optional");
        var address = Ui.input("Optional");
        if (existing != null) {
            name.setText(existing.name());
            phone.setText(existing.phone());
            email.setText(existing.email());
            address.setText(existing.address());
        }
        var fields = Ui.form();
        fields.add(Ui.field("Name", name), 0, 0, 2, 1);
        fields.addRow(1, Ui.field("Phone", phone), Ui.field("Email", email));
        fields.add(Ui.field("Address", address), 0, 2, 2, 1);
        Ui.editor(app.stage, (existing == null ? "Add " : "Edit ") + person, fields, () -> {
            app.service.saveContact(type, new Contact(existing == null ? 0 : existing.id(),
                    name.getText(), phone.getText(), email.getText(), address.getText()));
            refresh.run();
            app.status(existing == null ? "Contact added" : "Contact updated");
        });
    }

    static String status(StockBatch batch, LocalDate today) {
        if (batch.expired(today)) return "Expired";
        if (batch.expiring(today)) return "Expiring";
        if (batch.low()) return "Low stock";
        return "In stock";
    }

    static Label badge(String status) {
        var label = Ui.label(status, "stock-badge");
        label.getStyleClass().add(switch (status) {
            case "Expired" -> "badge-danger";
            case "Expiring", "Low stock" -> "badge-warning";
            default -> "badge-good";
        });
        return label;
    }

    private static boolean matchesStockFilter(StockBatch batch, LocalDate today, String filter) {
        return switch (filter) {
            case "Needs attention" -> batch.low() || batch.expiring(today) || batch.expired(today);
            case "Low stock" -> batch.low() && !batch.expired(today);
            case "Expiring soon" -> batch.expiring(today);
            case "Expired" -> batch.expired(today);
            case "In stock" -> !batch.expired(today) && !batch.low() && !batch.expiring(today);
            default -> true;
        };
    }

    static boolean matches(String query, String... values) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        return false;
    }

    static <T> void onOpen(TableView<T> table, Runnable open) {
        table.setRowFactory(ignored -> {
            var row = new TableRow<T>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) open.run();
            });
            return row;
        });
    }

    private static void change(Workspace app, Runnable save, Runnable refresh, String message) {
        try {
            save.run();
            refresh.run();
            app.status(message);
        } catch (IllegalArgumentException | UncheckedIOException e) {
            app.status(e.getMessage());
        }
    }
}
