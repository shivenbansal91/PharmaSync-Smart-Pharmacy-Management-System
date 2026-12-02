package edu.icet.ui;

import edu.icet.service.AccountService;
import edu.icet.service.AccountService.Account;
import edu.icet.service.PharmacyService;
import edu.icet.service.PharmacyService.Directory;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class Workspace extends BorderPane {
    enum Page {
        OVERVIEW("Overview", "home", "A look at your stock, sales and upcoming expiries."),
        INVENTORY("Inventory", "stock", "Find medicines, track batches and manage stock levels."),
        CHECKOUT("Checkout", "sale", "Build a sale and issue a receipt."),
        RECEIVING("Receiving", "receive", "Record a supplier delivery and add it to stock."),
        SUPPLIERS("Suppliers", "supplier", "Manage the suppliers who stock your pharmacy."),
        CUSTOMERS("Customers", "people", "Keep customer contact details available at checkout."),
        HISTORY("Transactions", "history", "Review sales receipts and supplier deliveries.");

        final String label;
        final String icon;
        final String description;

        Page(String label, String icon, String description) {
            this.label = label;
            this.icon = icon;
            this.description = description;
        }
    }

    final Stage stage;
    final PharmacyService service;
    private final AccountService accounts;
    private Account account;
    private BorderPane frame;
    private StackPane body;
    private HBox header;
    private Label notice;
    private final PauseTransition noticeTimer = new PauseTransition(Duration.seconds(4));
    private final Map<Page, Button> nav = new LinkedHashMap<>();
    private RegisterView checkout;
    private RegisterView receiving;

    public Workspace(Stage stage, PharmacyService service, AccountService accounts) {
        this.stage = stage;
        this.service = service;
        this.accounts = accounts;
        showLogin();
    }

    private void showLogin() {
        nav.clear();
        setCenter(new SignInView(accounts, signedIn -> {
            account = signedIn;
            showWorkspace();
        }, brand()));
    }

    private void staffAccounts() {
        var requests = new ListView<String>();
        requests.setId("staff-requests");
        requests.setPrefHeight(170);
        requests.setPlaceholder(Ui.label("No cashier requests waiting for approval.", "muted"));
        Runnable refresh = () -> requests.getItems().setAll(accounts.pendingCashiers(account));
        refresh.run();

        var feedback = Ui.label("", "success-text");
        feedback.setWrapText(true);
        var error = Ui.label("", "error-text");
        error.setWrapText(true);
        var approve = Ui.button("Approve", "primary",
                () -> reviewCashier(requests.getSelectionModel().getSelectedItem(), true, refresh, feedback, error));
        var decline = Ui.button("Decline", "secondary",
                () -> reviewCashier(requests.getSelectionModel().getSelectedItem(), false, refresh, feedback, error));
        approve.disableProperty().bind(requests.getSelectionModel().selectedItemProperty().isNull());
        decline.disableProperty().bind(approve.disableProperty());
        var actions = Ui.row(8, approve, decline, Ui.spacer());
        var content = new VBox(10, Ui.label("Pending cashier registrations", "section-title"),
                Ui.label("Confirm the username with the staff member before approving access.", "muted"),
                requests, actions, feedback, error);
        var dialog = Ui.dialog(stage, "Staff accounts", content, ButtonType.CLOSE);
        var add = Ui.button("Add cashier", "secondary", () -> {
            var owner = dialog.getDialogPane().getScene().getWindow();
            addCashier(owner, feedback);
        });
        actions.getChildren().add(add);
        dialog.showAndWait();
    }

    private void reviewCashier(String username, boolean approve, Runnable refresh,
                               Label feedback, Label error) {
        try {
            accounts.reviewCashier(account, username, approve);
            refresh.run();
            error.setText("");
            feedback.setText(approve ? username + " can now sign in as a cashier."
                    : "Registration declined for " + username + ".");
        } catch (IllegalArgumentException | java.io.UncheckedIOException e) {
            feedback.setText("");
            error.setText(e.getMessage());
        }
    }

    private void addCashier(javafx.stage.Window owner, Label feedback) {
        var username = Ui.input("Staff username");
        var password = new PasswordField();
        password.setPromptText("At least 8 characters");
        var confirmation = new PasswordField();
        var form = new VBox(10, Ui.field("Username", username), Ui.field("Password", password),
                Ui.field("Confirm password", confirmation));
        Ui.editor(owner, "Add cashier account", form, () -> {
            if (!password.getText().equals(confirmation.getText())) {
                throw new IllegalArgumentException("The passwords do not match.");
            }
            var cashier = accounts.createCashier(account, username.getText(), password.getText());
            feedback.setText("Cashier account created for " + cashier.username());
        });
    }

    private void showWorkspace() {
        frame = new BorderPane();
        body = new StackPane();
        header = new HBox();
        header.getStyleClass().add("topbar");
        notice = Ui.label("", "notice");
        notice.setVisible(false);
        notice.setMouseTransparent(true);
        StackPane.setAlignment(notice, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(notice, new Insets(0, 25, 22, 0));
        var center = new StackPane(body, notice);
        frame.setTop(header);
        frame.setCenter(center);
        noticeTimer.setOnFinished(event -> notice.setVisible(false));
        checkout = new RegisterView(this, false);
        receiving = account.manager() ? new RegisterView(this, true) : null;
        setLeft(sidebar());
        setCenter(frame);
        go(Page.OVERVIEW);
    }

    private VBox sidebar() {
        var rail = new VBox(21);
        rail.getStyleClass().add("sidebar");
        var links = new VBox(5);
        for (Page page : Page.values()) {
            if (!manager() && (page == Page.RECEIVING || page == Page.SUPPLIERS)) {
                continue;
            }
            var button = Ui.button(page.label, "nav-button", () -> go(page));
            button.setGraphic(Ui.graphic(page.icon));
            button.setMaxWidth(Double.MAX_VALUE);
            nav.put(page, button);
            links.getChildren().add(button);
        }
        var space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        var signOut = Ui.button("Sign out", "nav-button", () -> {
            if ((checkout.hasDraft() || (receiving != null && receiving.hasDraft()))
                    && !Ui.confirm(stage, "Discard unsaved items?", "Signing out clears your unsaved sale or delivery.")) {
                return;
            }
            noticeTimer.stop();
            account = null;
            setLeft(null);
            showLogin();
        });
        signOut.setGraphic(Ui.graphic("logout"));
        signOut.setMaxWidth(Double.MAX_VALUE);
        var user = new VBox(2, Ui.label(account.name(), "account-name"), Ui.label(account.username(), "account-caption"));
        var identity = Ui.row(9, Ui.label(manager() ? "M" : "C", "avatar"), user);
        var footer = new VBox(8, identity);
        if (manager()) {
            var staff = Ui.button("Staff accounts", "nav-button", this::staffAccounts);
            staff.setGraphic(Ui.graphic("people"));
            staff.setMaxWidth(Double.MAX_VALUE);
            footer.getChildren().add(staff);
        }
        footer.getChildren().add(signOut);
        footer.getStyleClass().add("nav-footer");
        rail.getChildren().addAll(brand(), links, space, footer);
        return rail;
    }

    private static HBox brand() {
        var mark = new StackPane(Ui.icon("plus"));
        mark.getStyleClass().add("brand-mark");
        var words = new VBox(0, Ui.label("PharmaSync", "brand-name"), Ui.label("Smart pharmacy", "brand-caption"));
        var brand = Ui.row(10, mark, words);
        brand.getStyleClass().add("brand");
        return brand;
    }

    void go(Page page) {
        go(page, "All batches");
    }

    private void go(Page page, String stockFilter) {
        if (!nav.containsKey(page)) {
            return;
        }
        nav.forEach((key, button) -> {
            button.getStyleClass().remove("nav-active");
            if (key == page) {
                button.getStyleClass().add("nav-active");
            }
        });
        String date = service.today().format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH));
        var breadcrumb = Ui.label("PharmaSync  /  " + page.label, "breadcrumb");
        header.getChildren().setAll(breadcrumb, Ui.spacer(), Ui.label(date, "top-date"));
        Node view = switch (page) {
            case OVERVIEW -> DashboardView.create(this);
            case INVENTORY -> CatalogView.inventory(this, stockFilter);
            case CHECKOUT -> checkout.view();
            case RECEIVING -> receiving.view();
            case SUPPLIERS -> CatalogView.directory(this, Directory.SUPPLIERS);
            case CUSTOMERS -> CatalogView.directory(this, Directory.CUSTOMERS);
            case HISTORY -> ReceiptView.history(this);
        };
        body.getChildren().setAll(view);
    }

    void showStock(String filter) {
        go(Page.INVENTORY, filter);
    }

    static VBox page(Page page, Node... actions) {
        var heading = new VBox(3, Ui.label(page.label, "page-title"), Ui.label(page.description, "page-caption"));
        var title = Ui.row(10, heading, Ui.spacer());
        title.getChildren().addAll(actions);
        var content = new VBox(16, title);
        content.getStyleClass().add("page");
        return content;
    }

    boolean manager() {
        return account.manager();
    }

    String operator() {
        return account.name();
    }

    void status(String text) {
        notice.setText(text);
        notice.setVisible(true);
        noticeTimer.playFromStart();
    }
}
