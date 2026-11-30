package edu.fcai.pp.parallel_merge_sort_fork_join.utill;
import java.util.Comparator;

public final class MergeHelper {
    
    private MergeHelper() {}
    
    public static void merge(int[] arr, int[] aux, int left, int mid, int right) {
        if (left >= right || mid < left || mid >= right) {
            return;
        }

        if (arr[mid] <= arr[mid + 1]) {
            return;
        }

        System.arraycopy(arr, left, aux, left, right - left + 1);

        int i = left;
        int j = mid + 1;
        int k = left;

        while (i <= mid && j <= right) {
            if (aux[i] <= aux[j]) { 
                arr[k++] = aux[i++];
            } else {
                arr[k++] = aux[j++];
            }
        }
        
        while (i <= mid) {
            arr[k++] = aux[i++];
        }
    }
    
    
    public static <T> void merge(T[] arr, T[] aux, int left, int mid, int right, Comparator<? super T> comp) {
        if (left >= right || mid < left || mid >= right) {
            return;
        }

        if (comp.compare(arr[mid], arr[mid + 1]) <= 0) {
            return;
        }

        System.arraycopy(arr, left, aux, left, right - left + 1);

        int i = left;
        int j = mid + 1;
        int k = left;

        while (i <= mid && j <= right) {
            if (comp.compare(aux[i], aux[j]) <= 0) { 
                arr[k++] = aux[i++];
            } else {
                arr[k++] = aux[j++];
            }
        }

        while (i <= mid) {
            arr[k++] = aux[i++];
        }
    }
}