package edu.icet;

import edu.icet.repository.DataFiles;
import edu.icet.repository.LocalStore;
import edu.icet.service.AccountService;
import edu.icet.service.PharmacyService;
import edu.icet.ui.Workspace;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;

public class Starter extends Application {
    private LocalStore store;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        PharmacyService service;
        AccountService accounts;
        try {
            Path dataFile = DataFiles.resolve();
            store = new LocalStore(dataFile);
            service = new PharmacyService(store, Clock.systemDefaultZone());
            accounts = new AccountService(dataFile);
        } catch (IOException e) {
            if (store != null) {
                store.close();
                store = null;
            }
            var alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
            alert.setHeaderText(Brand.NAME + " could not open its data");
            alert.showAndWait();
            return;
        }
        Rectangle2D display = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1280, display.getWidth());
        double height = Math.min(810, display.getHeight());
        var scene = new Scene(new Workspace(stage, service, accounts), width, height);
        scene.getStylesheets().add(getClass().getResource("/css/Style.css").toExternalForm());
        stage.setTitle(Brand.TITLE);
        stage.setMinWidth(Math.min(1000, width));
        stage.setMinHeight(Math.min(630, height));
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }

    @Override
    public void stop() throws IOException {
        if (store != null) {
            store.close();
        }
    }
}
