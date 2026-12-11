package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * Controller for the Custom Objects (Comparator) tab.
 */
public class CustomObjectsController {

    private static final String[] NAMES = {
            "Omar Hassan", "Salma Tarek", "Youssef Adel", "Nourhan Ali", "Karim Nabil",
            "Mariam Samy", "Ahmed Sherif", "Hana Wael", "Ziad Ashraf", "Laila Mostafa",
            "Mostafa Khaled", "Farah Amr", "Seif Eldin", "Jana Hany", "Tarek Magdy",
            "Dina Fathy", "Ali Essam", "Yara Gamal", "Badr Rami", "Nadine Ossama"
    };
    private static final String[] DEPARTMENTS = {"CS", "IS", "AI", "IT"};

    @FXML private ComboBox<String> sortByBox;
    @FXML private ComboBox<String> algoBox;
    @FXML private TableView<Student> table;
    @FXML private TableColumn<Student, Integer> idCol;
    @FXML private TableColumn<Student, String> nameCol;
    @FXML private TableColumn<Student, String> gpaCol;
    @FXML private TableColumn<Student, String> deptCol;
    @FXML private Label statusLabel;

    @FXML
    private void initialize() {
        sortByBox.getItems().addAll(
                "GPA (High to Low)", "Name (A to Z)", "ID (Ascending)", "Department then GPA");
        sortByBox.setValue("GPA (High to Low)");

        algoBox.getItems().addAll("Parallel Merge Sort", "Sequential Merge Sort");
        algoBox.setValue("Parallel Merge Sort");

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        bindColumn(idCol, Student::id);
        bindColumn(nameCol, Student::name);
        bindColumn(gpaCol, s -> String.format("%.2f", s.gpa()));
        bindColumn(deptCol, Student::department);

        onGenerate();
    }

    @FXML
    private void onGenerate() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<Student> list = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            int id = 202400 + rng.nextInt(1, 900);
            double gpa = Math.round((2.0 + rng.nextDouble() * 2.0) * 100.0) / 100.0;
            String dept = DEPARTMENTS[rng.nextInt(DEPARTMENTS.length)];
            list.add(new Student(id, NAMES[i], gpa, dept));
        }
        table.getItems().setAll(list);
        statusLabel.setText("Generated 20 sample students — ready to sort.");
    }

    @FXML
    private void onSort() {
        Student[] arr = table.getItems().toArray(new Student[0]);
        Comparator<Student> comp = selectedComparator();
        String algo = algoBox.getValue();

        long start = System.nanoTime();
        if ("Parallel Merge Sort".equals(algo)) {
            SortConfig cfg = new SortConfig(4, Runtime.getRuntime().availableProcessors(), SortObserver.NO_OP);
            try (ParallelMergeSort sorter = new ParallelMergeSort(cfg)) {
                sorter.sort(arr, comp);
            }
        } else {
            new SequentialMergeSort().sort(arr, comp);
        }
        double ms = (System.nanoTime() - start) / 1_000_000.0;
        boolean valid = SortValidator.isSorted(arr, comp);

        table.getItems().setAll(arr);
        statusLabel.setText(String.format("%s by %s finished in %.3f ms — %s",
                algo, sortByBox.getValue(), ms, valid ? "Verified Sorted" : "Verification Failed"));
    }

    private static <T> void bindColumn(TableColumn<Student, T> column, Function<Student, T> fn) {
        column.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(fn.apply(d.getValue())));
    }

    private Comparator<Student> selectedComparator() {
        return switch (sortByBox.getValue()) {
            case "Name (A to Z)" -> Comparator.comparing(Student::name);
            case "ID (Ascending)" -> Comparator.comparingInt(Student::id);
            case "Department then GPA" -> Comparator.comparing(Student::department)
                    .thenComparing(Comparator.comparingDouble(Student::gpa).reversed());
            default -> Comparator.comparingDouble(Student::gpa).reversed();
        };
    }
}
