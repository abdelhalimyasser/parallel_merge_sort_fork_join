module edu.fcai.parallel.parallel_merge_sort_fork_join {
    requires javafx.controls;
    requires javafx.fxml;
    requires org.jetbrains.annotations;

    opens edu.fcai.pp.parallel_merge_sort_fork_join.ui to javafx.fxml;
    exports edu.fcai.pp.parallel_merge_sort_fork_join;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.ui;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.contracts;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.sequential;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.parallel;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.benchmark;
    exports edu.fcai.pp.parallel_merge_sort_fork_join.utill;
}
