package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Thread-safe SortObserver that records each Split and Merge step for small arrays.
 */
public class SimpleStepRecorder implements SortObserver {

    private final int[] currentView;
    private final List<SortStep> steps = Collections.synchronizedList(new ArrayList<>());

    public SimpleStepRecorder(int[] sharedArray) {
        this.currentView = sharedArray.clone();
    }

    @Override
    public void onSplit(int left, int mid, int right) {
        record("SPLIT", left, mid, right);
    }

    @Override
    public void onMerge(int left, int mid, int right) {
        record("MERGE", left, mid, right);
    }

    private synchronized void record(String type, int left, int mid, int right) {
        if ("MERGE".equals(type)) {
            // MergeSortTask sorts leaf subarrays in a local copy before copying back to the
            // shared array, so sorting [left..right] here keeps every snapshot accurate and race-free.
            Arrays.sort(currentView, left, right + 1);
        }
        steps.add(new SortStep(
                type, left, mid, right, Thread.currentThread().getName(), currentView.clone()));
    }

    public List<SortStep> getSteps() {
        return List.copyOf(steps);
    }
}
