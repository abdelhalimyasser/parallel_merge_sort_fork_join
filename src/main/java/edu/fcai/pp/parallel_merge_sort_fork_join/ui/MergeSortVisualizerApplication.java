package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

/**
 * Main JavaFX application for the Parallel Merge Sort Visualizer.
 */
public class MergeSortVisualizerApplication extends Application {

    public static final String FXML_PATH = "/edu/fcai/pp/parallel_merge_sort_fork_join/ui/visualizer.fxml";
    public static final String WINDOW_TITLE = "Parallel Merge Sort Visualizer";

    private MergeSortVisualizerController controller;

    @Override
    public void start(Stage stage) throws IOException {
        URL fxmlUrl = MergeSortVisualizerApplication.class.getResource(FXML_PATH);
        if (fxmlUrl == null) {
            throw new IllegalStateException("Could not locate FXML resource: " + FXML_PATH);
        }

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        Parent root = loader.load();
        controller = loader.getController();

        Scene scene = new Scene(root, 1360, 860);
        stage.setTitle(WINDOW_TITLE);
        stage.setMinWidth(1040);
        stage.setMinHeight(700);
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (controller != null) {
                controller.shutdown();
            }
        });
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
