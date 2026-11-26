module edu.fcai.parallel.parallel_merge_sort_fork_join {
    requires javafx.controls;
    requires javafx.fxml;

    opens edu.fcai.parallel.parallel_merge_sort_fork_join.ui to javafx.fxml;
    exports edu.fcai.parallel.parallel_merge_sort_fork_join;
    exports edu.fcai.parallel.parallel_merge_sort_fork_join.ui;
}