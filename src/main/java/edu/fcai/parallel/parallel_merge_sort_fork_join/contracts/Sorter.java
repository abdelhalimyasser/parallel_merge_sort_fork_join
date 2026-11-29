package edu.fcai.parallel.parallel_merge_sort_fork_join.contracts;

import java.util.Comparator;

public interface Sorter {
    public void sort(int[] array);
    public <T> void sort(T[] array, Comparator<? super T> comparator);
    public String getSortName();
}
