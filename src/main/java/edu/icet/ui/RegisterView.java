package edu.icet.ui;

import edu.icet.model.Contact;
import edu.icet.model.StockBatch;
import edu.icet.model.Transaction;
import edu.icet.service.PharmacyService.OrderLine;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;

import static edu.icet.ui.Workspace.Page.*;

final class RegisterView {
    private static final Contact WALK_IN = new Contact(0, "Walk-in", "", "", "");

    private record Entry(int id, String name, String batch, int quantity, BigDecimal price) {
        BigDecimal total() {
            return price.multiply(BigDecimal.valueOf(quantity));
        }
    }

    private final Workspace app;
    private final boolean receiving;
    private final LinkedHashMap<Integer, Entry> draft = new LinkedHashMap<>();
    private int contactId;
    private String payment = "Cash";
    private String discountText = "";

    RegisterView(Workspace app, boolean receiving) {
        this.app = app;
        this.receiving = receiving;
    }

    boolean hasDraft() {
        return !draft.isEmpty();
    }

    VBox view() {
        var root = Workspace.page(receiving ? RECEIVING : CHECKOUT,
                Ui.button("Transactions", "secondary", () -> app.go(HISTORY)));
        refreshDraftPrices();
        var query = Ui.input("Search medicine or batch");
        var stock = Ui.<StockBatch>table(receiving ? "No eligible batches for this supplier."
                : "No sellable batches match your search.");
        stock.getColumns().setAll(List.of(Ui.column("Medicine", 182, StockBatch::name),
                Ui.column("Batch", 72, StockBatch::batch), Ui.column("Units", 60, StockBatch::quantity),
                Ui.column("Retail", 78, StockBatch::price, Ui::money)));
        stock.setMinHeight(150);
        var contacts = new ComboBox<Contact>();
        if (!receiving) {
            contacts.getItems().add(WALK_IN);
        }
        contacts.getItems().addAll(receiving ? app.service.data().suppliers() : app.service.data().customers());
        contacts.setPromptText(receiving ? "Select supplier" : "Walk-in");
        contacts.getItems().stream().filter(contact -> contact.id() == contactId).findFirst().ifPresent(contacts::setValue);
        if (!receiving && contacts.getValue() == null) {
            contacts.setValue(WALK_IN);
            contactId = 0;
        }
        Runnable refreshStock = () -> {
            var today = app.service.today();
            if (receiving) stock.setPlaceholder(Ui.label(contactId == 0
                    ? "Choose a supplier to see its batches." : "No eligible batches for this supplier.", "muted"));
            var rows = app.service.data().stock().stream().filter(batch ->
                    !batch.expired(today) && CatalogView.matches(query.getText(), batch.name(), batch.batch())
                            && (receiving ? batch.supplierId() == contactId : batch.quantity() > 0)).toList();
            stock.getItems().setAll(rows);
        };

        var cart = Ui.<Entry>table(receiving ? "No items in this delivery." : "Your cart is empty.");
        cart.setFixedCellSize(38);
        cart.setMinHeight(130);
        cart.getColumns().setAll(List.of(Ui.column("Item", 135, Entry::name),
                Ui.column("Qty", 45, Entry::quantity), Ui.column("Amount", 82, Entry::total, Ui::money)));
        var subtotal = Ui.label("", "total-value");
        var total = Ui.label("", "grand-total");
        var error = Ui.label("", "error-text");
        error.setWrapText(true);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        error.visibleProperty().bind(error.managedProperty());

        var discount = Ui.input("0.00");
        discount.setText(discountText);
        var method = new ComboBox<>(FXCollections.observableArrayList("Cash", "Card", "UPI"));
        method.setValue(payment);
        method.valueProperty().addListener((o, before, after) -> payment = after);
        Runnable refreshTotals = () -> {
            BigDecimal amount = draft.values().stream().map(Entry::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            subtotal.setText(Ui.money(amount));
            try {
                BigDecimal reduction = receiving || discount.getText().isBlank()
                        ? BigDecimal.ZERO : Ui.decimal(discount.getText(), "discount");
                total.setText(reduction.compareTo(amount) <= 0 ? Ui.money(amount.subtract(reduction)) : "—");
            } catch (IllegalArgumentException e) {
                total.setText("—");
            }
        };
        Runnable refreshCart = () -> {
            cart.getItems().setAll(draft.values());
            refreshTotals.run();
        };
        discount.textProperty().addListener((o, before, after) -> {
            discountText = after;
            refreshTotals.run();
        });
        contacts.valueProperty().addListener((o, before, after) -> {
            contactId = after == null ? 0 : after.id();
            error.setText("");
            refreshStock.run();
        });

        var quantity = Ui.input("1");
        quantity.setText("1");
        var cost = Ui.input("0.00");
        VBox qtyField = Ui.field("Quantity", quantity);
        qtyField.setPrefWidth(96);
        var add = Ui.button(receiving ? "Add to delivery" : "Add to cart", "primary", () -> {
            StockBatch batch = stock.getSelectionModel().getSelectedItem();
            try {
                int units = Ui.integer(quantity.getText(), "Quantity");
                if (units <= 0) {
                    throw new IllegalArgumentException("Quantity must be greater than zero.");
                }
                Entry previous = draft.get(batch.id());
                long combined = (long) units + (previous == null ? 0 : previous.quantity());
                if (combined > Integer.MAX_VALUE || (!receiving && combined > batch.quantity())) {
                    throw new IllegalArgumentException(receiving ? "Quantity is too large."
                            : "Only " + batch.quantity() + " units are available in this batch.");
                }
                BigDecimal price = receiving ? Ui.decimal(cost.getText(), "unit cost") : batch.price();
                if (receiving && previous != null && previous.price().compareTo(price) != 0) {
                    throw new IllegalArgumentException("Remove the existing line before changing its unit cost.");
                }
                draft.put(batch.id(), new Entry(batch.id(), batch.name(), batch.batch(), (int) combined, price));
                quantity.setText("1");
                error.setText("");
                refreshCart.run();
                app.status(receiving ? "Added to delivery" : "Added to cart");
            } catch (IllegalArgumentException e) {
                error.setText(e.getMessage());
            }
        });
        add.disableProperty().bind(stock.getSelectionModel().selectedItemProperty().isNull());
        quantity.setOnAction(event -> add.fire());
        cost.setOnAction(event -> add.fire());
        var entry = Ui.row(9, qtyField);
        entry.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
        if (receiving) {
            var costField = Ui.field("Unit cost (₹)", cost);
            costField.setPrefWidth(120);
            entry.getChildren().add(costField);
        }
        entry.getChildren().addAll(Ui.spacer(), add);
        var stockPanel = Ui.panel(12, Ui.label("Available batches", "section-title"), query, stock, entry);
        HBox.setHgrow(stockPanel, Priority.ALWAYS);

        var remove = Ui.button("Remove selected", "text-button", () -> {
            draft.remove(cart.getSelectionModel().getSelectedItem().id());
            refreshCart.run();
        });
        remove.disableProperty().bind(cart.getSelectionModel().selectedItemProperty().isNull());
        if (receiving) contacts.disableProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(cart.getItems()));
        var clear = Ui.button("Clear", "text-button", () -> {
            if (Ui.confirm(app.stage, "Clear all items?", "This removes the items in the current draft.")) {
                draft.clear();
                error.setText("");
                refreshCart.run();
            }
        });
        clear.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(cart.getItems()));
        var complete = Ui.button(receiving ? "Save delivery" : "Complete sale", "primary", () -> {
            try {
                var lines = draft.values().stream().map(item -> new OrderLine(item.id(), item.quantity(), item.price())).toList();
                Transaction transaction;
                if (receiving) {
                    transaction = app.service.receive(lines, contactId, app.operator());
                } else {
                    var reduction = discountText.isBlank() ? BigDecimal.ZERO : Ui.decimal(discountText, "discount");
                    transaction = app.service.checkout(lines, contactId, payment, reduction, app.operator());
                }
                draft.clear();
                discount.clear();
                error.setText("");
                refreshCart.run();
                refreshStock.run();
                app.status((receiving ? "Delivery " : "Sale ") + transaction.reference() + " saved");
                ReceiptView.show(app, transaction);
            } catch (IllegalArgumentException | UncheckedIOException e) {
                error.setText(e.getMessage());
            }
        });
        complete.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(cart.getItems()));
        complete.setMaxWidth(Double.MAX_VALUE);
        var cartHeader = Ui.row(8, Ui.label(receiving ? "Delivery" : "Current sale", "section-title"), Ui.spacer(), clear);
        var summary = Ui.panel(9, cartHeader, Ui.field(receiving ? "Supplier" : "Customer", contacts),
                cart, Ui.row(8, remove, Ui.spacer(), Ui.label("Subtotal", "muted"), subtotal));
        if (!receiving) {
            var paymentField = Ui.field("Payment", method);
            var discountField = Ui.field("Discount (₹)", discount);
            HBox.setHgrow(paymentField, Priority.ALWAYS);
            HBox.setHgrow(discountField, Priority.ALWAYS);
            summary.getChildren().add(Ui.row(8, paymentField, discountField));
        }
        var totalRow = Ui.row(8, Ui.label("Total", "field-label"), Ui.spacer(), total);
        totalRow.getStyleClass().add("receipt-total-row");
        summary.getChildren().addAll(totalRow, error, complete);
        summary.setMinWidth(305);
        summary.setPrefWidth(357);
        var sections = new HBox(14, stockPanel, summary);
        VBox.setVgrow(sections, Priority.ALWAYS);
        root.getChildren().add(sections);
        query.textProperty().addListener((o, before, after) -> refreshStock.run());
        refreshStock.run();
        refreshCart.run();
        return root;
    }

    private void refreshDraftPrices() {
        if (receiving) return;
        for (StockBatch batch : app.service.data().stock()) {
            draft.computeIfPresent(batch.id(), (id, line) ->
                    new Entry(id, batch.name(), batch.batch(), line.quantity(), batch.price()));
        }
    }
}
