package edu.fcai.pp.parallel_merge_sort_fork_join.contracts;

public interface SortObserver {

    SortObserver NO_OP = new SortObserver() {
        @Override
        public void onSplit(int left, int mid, int right) {
        }

        @Override
        public void onMerge(int left, int mid, int right) {
        }
    };

    void onSplit(int left, int mid, int right);

    void onMerge(int left, int mid, int right);
}