package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

/**
 * Sample domain object for demonstrating generic Comparator sorting.
 */
public record Student(
        int id,
        String name,
        double gpa,
        String department
) {
}
