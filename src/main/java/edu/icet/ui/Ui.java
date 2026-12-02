package edu.icet.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;

final class Ui {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final NumberFormat RUPEES = NumberFormat.getCurrencyInstance(Locale.of("en", "IN"));

    private Ui() {}

    static String money(BigDecimal value) {
        return RUPEES.format(value);
    }

    static Label label(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    static Button button(String text, String style, Runnable action) {
        var button = new Button(text);
        button.getStyleClass().add(style);
        button.setOnAction(event -> action.run());
        return button;
    }

    static HBox row(double gap, Node... children) {
        var row = new HBox(gap, children);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    static VBox panel(double gap, Node... children) {
        var panel = new VBox(gap, children);
        panel.getStyleClass().add("panel");
        return panel;
    }

    static Region spacer() {
        var space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    static TextField input(String prompt) {
        var text = new TextField();
        text.setPromptText(prompt);
        text.setMaxWidth(Double.MAX_VALUE);
        return text;
    }

    static VBox field(String name, Control input) {
        var label = label(name, "field-label");
        label.setLabelFor(input);
        input.setMaxWidth(Double.MAX_VALUE);
        return new VBox(5, label, input);
    }

    static ScrollPane scroll(Node content) {
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return scroll;
    }

    static <T> TableView<T> table(String emptyText) {
        var table = new TableView<T>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(label(emptyText, "muted"));
        table.setFixedCellSize(46);
        VBox.setVgrow(table, Priority.ALWAYS);
        return table;
    }

    static <T, V> TableColumn<T, V> column(String title, double width, Function<T, V> value) {
        var column = new TableColumn<T, V>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        return column;
    }

    static <T, V> TableColumn<T, V> column(String title, double width, Function<T, V> value,
                                            Function<V, String> format) {
        var column = column(title, width, value);
        column.setCellFactory(ignored -> new TableCell<>() {
            @Override
            protected void updateItem(V item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : format.apply(item));
            }
        });
        return column;
    }

    static GridPane form() {
        var grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(12);
        var left = new ColumnConstraints();
        left.setPercentWidth(50);
        var right = new ColumnConstraints();
        right.setPercentWidth(50);
        grid.getColumnConstraints().addAll(left, right);
        return grid;
    }

    static Dialog<ButtonType> dialog(Window owner, String title, Node content, ButtonType... buttons) {
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(owner);
        dialog.setTitle(title + " | PharmaSync");
        var pane = dialog.getDialogPane();
        pane.getStylesheets().add(Ui.class.getResource("/css/Style.css").toExternalForm());
        pane.getStyleClass().add("care-dialog");
        pane.setHeaderText(title);
        pane.setContent(content);
        pane.getButtonTypes().addAll(buttons);
        pane.setPrefWidth(550);
        return dialog;
    }

    static void editor(Window owner, String title, Node fields, Runnable save) {
        var error = label("", "error-text");
        error.setWrapText(true);
        var content = new VBox(12, fields, error);
        var submit = new ButtonType("Save changes", ButtonBar.ButtonData.OK_DONE);
        var dialog = dialog(owner, title, content, submit, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(submit).getStyleClass().add("primary");
        dialog.getDialogPane().lookupButton(submit).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                save.run();
            } catch (IllegalArgumentException | java.io.UncheckedIOException e) {
                error.setText(e.getMessage());
                event.consume();
            }
        });
        dialog.showAndWait();
    }

    static boolean confirm(Window owner, String title, String description) {
        var message = label(description, "muted");
        message.setWrapText(true);
        var remove = new ButtonType("Remove", ButtonBar.ButtonData.OK_DONE);
        var dialog = dialog(owner, title, message, ButtonType.CANCEL, remove);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        dialog.getDialogPane().lookupButton(remove).getStyleClass().add("danger");
        return dialog.showAndWait().filter(remove::equals).isPresent();
    }

    static int integer(String text, String field) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be a whole number.");
        }
    }

    static BigDecimal decimal(String text, String field) {
        if (!text.strip().matches("[0-9]{1,7}(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Enter " + field + " as an amount with up to two decimal places.");
        }
        return new BigDecimal(text.strip());
    }

    static SVGPath icon(String name) {
        var path = new SVGPath();
        path.getStyleClass().add("line-icon");
        path.setContent(switch (name) {
            case "home" -> "M2 3H8V9H2Z M12 3H18V9H12Z M2 13H8V19H2Z M12 13H18V19H12Z";
            case "stock" -> "M2 6L10 2L18 6V15L10 19L2 15Z M2 6L10 10L18 6 M10 10V19";
            case "sale" -> "M2 3H4L7 13H16L18 6H5 M8 17H9 M15 17H16";
            case "receive" -> "M2 11V18H18V11 M5 11L7 14H13L15 11 M10 2V11 M6 7L10 11L14 7";
            case "supplier" -> "M2 5H12V15H2Z M12 8H16L18 11V15H12 M5 18H6 M15 18H16";
            case "people" -> "M10 10A4 4 0 1 0 10 2A4 4 0 0 0 10 10 M2 19V17A8 5 0 0 1 18 17V19";
            case "history" -> "M10 19A8 8 0 1 0 3 7 M2 3V8H7 M10 6V11L14 13";
            case "logout" -> "M9 3H3V17H9 M8 10H18 M14 6L18 10L14 14";
            case "plus" -> "M10 4V16 M4 10H16";
            default -> "M4 10H16 M11 5L16 10L11 15";
        });
        return path;
    }

    static StackPane graphic(String name) {
        var stack = new StackPane(icon(name));
        stack.setPrefSize(20, 20);
        stack.setMinSize(20, 20);
        return stack;
    }

    static void inset(Node node, double top) {
        VBox.setMargin(node, new Insets(top, 0, 0, 0));
    }
}
