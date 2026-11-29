package edu.fcai.pp.parallel_merge_sort_fork_join.utill;


import java.util.concurrent.ThreadLocalRandom;


public final class ArrayGenerator {
    private ArrayGenerator() {}

    public static int[] randomIntArray(final int size)
    {
        validateSize(size);

        int[] arr = new int[size];
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int i = 0; i < size; i++)
            arr[i] = rng.nextInt();

        return arr;
    }
    public static int[] sortedIntArray(final int size, final int start)
    {
        validateSize(size);

        int[] arr = new int[size];

        for (int i = start; i < size; i++)
            arr[i] = i;

        return arr;
    }

    public static int[] sortedIntArray(final int size)
    {
        validateSize(size);
        return sortedIntArray(size, 0);
    }

    public static int[] reverseIntArray(final int size)
    {
        validateSize(size);

        int[] arr = new int[size];

        for (int i = 0; i < size; i++)
            arr[i] = size - i;

        return arr;
    }
    public static int[] duplicatesIntArray(final int size, final int uniqueCount)
    {
        validateSize(size);

        int[] arr = new int[size];

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < size; i++)
            arr[i] = rng.nextInt(uniqueCount);

        return arr;
    }

    private static void validateSize(final int size) {
        if (size < 0) {
            throw new IllegalArgumentException("Array size cannot be negative");
        }
    }
}
