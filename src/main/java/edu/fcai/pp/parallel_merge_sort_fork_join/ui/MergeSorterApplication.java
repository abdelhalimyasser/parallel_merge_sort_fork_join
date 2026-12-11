package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

/**
 * Compatibility entry-point class matching the existing {@code javafx-maven-plugin}
 * {@code mainClass} configuration in {@code pom.xml}. Delegates completely to
 * {@link MergeSortVisualizerApplication}.
 */
public class MergeSorterApplication extends MergeSortVisualizerApplication {

    public static void main(String[] args) {
        launch(args);
    }
}
