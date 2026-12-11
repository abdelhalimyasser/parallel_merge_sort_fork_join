package edu.fcai.pp.parallel_merge_sort_fork_join;

import edu.fcai.pp.parallel_merge_sort_fork_join.ui.SortApp;
import javafx.application.Application;

/**
 * Non-Application launcher entry point for starting the JavaFX application directly from IDEs or classpath runs.
 */
public class Launcher {

    public static void main(String[] args) {
        Application.launch(SortApp.class, args);
    }
}
