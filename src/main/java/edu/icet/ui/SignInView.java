package edu.icet.ui;

import edu.icet.Brand;
import edu.icet.service.AccountService;
import edu.icet.service.AccountService.Account;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.UncheckedIOException;
import java.util.function.Consumer;

final class SignInView extends HBox {
    private enum Mode { FIRST_MANAGER, MANAGER, CASHIER, REGISTER }

    private final AccountService accounts;
    private final Consumer<Account> onSignIn;
    private final StackPane form = new StackPane();

    SignInView(AccountService accounts, Consumer<Account> onSignIn, Node brand) {
        this.accounts = accounts;
        this.onSignIn = onSignIn;

        var left = new VBox(20, brand, Ui.label("A clear view\nof your pharmacy.", "login-hero"),
                Ui.label("Inventory, checkout and supplier deliveries in one place.", "login-caption"));
        left.setAlignment(Pos.CENTER_LEFT);
        left.setMinWidth(350);
        left.setMaxWidth(Double.MAX_VALUE);
        left.getStyleClass().add("login-left");
        setHgrow(left, Priority.ALWAYS);

        form.setMinWidth(475);
        form.getStyleClass().add("login-right");
        getChildren().addAll(left, form);
        show(accounts.needsSetup() ? Mode.FIRST_MANAGER : Mode.MANAGER, "", "");
    }

    private void show(Mode mode, String username, String success) {
        boolean setup = mode == Mode.FIRST_MANAGER;
        boolean registration = mode == Mode.REGISTER;
        boolean creating = setup || registration;

        var user = Ui.input("Username");
        user.setId("staff-username");
        user.setText(username);
        var password = new PasswordField();
        password.setId("staff-password");
        password.setPromptText(creating ? "At least 8 characters" : "Password");
        var repeat = new PasswordField();
        repeat.setId("confirm-staff-password");
        repeat.setPromptText("Confirm password");
        var error = message("", "error-text");

        String title = switch (mode) {
            case FIRST_MANAGER -> "Set up " + Brand.NAME;
            case MANAGER -> "Manager sign-in";
            case CASHIER -> "Cashier sign-in";
            case REGISTER -> "Register as a cashier";
        };
        String description = switch (mode) {
            case FIRST_MANAGER -> "Create the store manager account for this computer.";
            case MANAGER -> "Sign in to manage stock, deliveries and staff accounts.";
            case CASHIER -> "Sign in to use checkout and manage customer records.";
            case REGISTER -> "Choose a username and password. Your manager will need to approve the request.";
        };
        String action = switch (mode) {
            case FIRST_MANAGER -> "Create manager account";
            case REGISTER -> "Request registration";
            default -> "Sign in";
        };
        var submit = Ui.button(action, "primary", () -> {
            try {
                if (creating && !password.getText().equals(repeat.getText())) {
                    throw new IllegalArgumentException("The passwords do not match.");
                }
                if (registration) {
                    var requested = accounts.registerCashier(user.getText(), password.getText());
                    password.clear();
                    repeat.clear();
                    show(Mode.CASHIER, requested, "Registration sent. Ask your manager to approve your account.");
                    return;
                }
                Account account = setup ? accounts.createManager(user.getText(), password.getText())
                        : accounts.authenticate(user.getText(), password.getText(), mode == Mode.MANAGER);
                if (account == null) {
                    throw new IllegalArgumentException("The username or password is incorrect.");
                }
                password.clear();
                repeat.clear();
                onSignIn.accept(account);
            } catch (IllegalArgumentException | UncheckedIOException e) {
                error.setText(e.getMessage());
            }
        });
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);

        var fields = new VBox(13);
        if (!creating) {
            var group = new ToggleGroup();
            var manager = roleButton("Manager", group, mode == Mode.MANAGER, Mode.MANAGER, user);
            var cashier = roleButton("Cashier", group, mode == Mode.CASHIER, Mode.CASHIER, user);
            var options = new HBox(6, manager, cashier);
            options.getStyleClass().add("role-switch");
            fields.getChildren().add(options);
        }
        fields.getChildren().addAll(Ui.label(title, "page-title"), message(description, "muted"),
                message(success, "success-text"), Ui.field("Username", user), Ui.field("Password", password));
        if (creating) {
            fields.getChildren().add(Ui.field("Confirm password", repeat));
        }
        fields.getChildren().addAll(submit, error);
        if (registration) {
            fields.getChildren().add(Ui.button("Back to sign-in", "text-button",
                    () -> show(Mode.CASHIER, user.getText(), "")));
        } else if (!setup) {
            fields.getChildren().add(Ui.row(6, Ui.label("New cashier?", "muted"),
                    Ui.button("Register", "text-button", () -> show(Mode.REGISTER, "", ""))));
        }
        fields.setMaxWidth(356);
        fields.setAlignment(Pos.CENTER_LEFT);
        form.getChildren().setAll(fields);
    }

    private ToggleButton roleButton(String text, ToggleGroup group, boolean selected,
                                    Mode target, javafx.scene.control.TextField username) {
        var button = new ToggleButton(text);
        button.getStyleClass().add("role-button");
        button.setToggleGroup(group);
        button.setSelected(selected);
        button.setMaxWidth(Double.MAX_VALUE);
        setHgrow(button, Priority.ALWAYS);
        button.setOnAction(event -> {
            if (selected) {
                button.setSelected(true);
            } else {
                show(target, username.getText(), "");
            }
        });
        return button;
    }

    private static javafx.scene.control.Label message(String text, String style) {
        var label = Ui.label(text, style);
        label.setWrapText(true);
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.managedProperty().bind(label.visibleProperty());
        return label;
    }
}
