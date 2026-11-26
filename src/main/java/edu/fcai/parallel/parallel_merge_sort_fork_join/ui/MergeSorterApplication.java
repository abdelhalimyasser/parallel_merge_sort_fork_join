package edu.fcai.parallel.parallel_merge_sort_fork_join.ui;

import java.io.IOException;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class MergeSorterApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(MergeSorterApplication.class.getResource("../../main.fxml"));
        Scene scene = new Scene(fxmlLoader.load(), 320, 240);
        stage.setTitle("Merge Sorter");
        stage.setScene(scene);
        stage.show();
    }
}
