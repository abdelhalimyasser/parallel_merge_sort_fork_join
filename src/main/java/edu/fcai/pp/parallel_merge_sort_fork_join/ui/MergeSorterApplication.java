package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import java.io.IOException;
import java.net.URL;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class MergeSorterApplication extends Application {

    private static final String VIEW_PATH =
            "/edu/fcai/pp/parallel_merge_sort_fork_join/ui/main.fxml";
    private static final String STYLES_PATH =
            "/edu/fcai/pp/parallel_merge_sort_fork_join/ui/styles.css";

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(MergeSorterApplication.class.getResource(VIEW_PATH));
        Parent root = loader.load();

        Scene scene = new Scene(root, 1120, 860);
        URL styles = MergeSorterApplication.class.getResource(STYLES_PATH);
        if (styles != null) {
            scene.getStylesheets().add(styles.toExternalForm());
        }

        MergeSorterController controller = loader.getController();
        stage.setTitle("Merge Sort Lab | Fork/Join");
        stage.setMinWidth(920);
        stage.setMinHeight(720);
        stage.setScene(scene);
        stage.setOnHidden(event -> controller.shutdown());
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
