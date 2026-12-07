package edu.fcai.pp.parallel_merge_sort_fork_join.benchmark;

public record BenchmarkResult(String algorithm,String distribution,int size,
                                int threshold,double timeMs,double speedup) {
    public BenchmarkResult {
        if (algorithm == null || algorithm.isBlank()) {
            throw new IllegalArgumentException("Algorithm name must not be null or blank");
        }
        if (distribution == null || distribution.isBlank()) {
            throw new IllegalArgumentException("Distribution must not be null or blank");
        }
        if (size < 0) {
            throw new IllegalArgumentException("Array size cannot be negative");
        }
        if (threshold < 0) {
            throw new IllegalArgumentException("Threshold cannot be negative");
        }
        if (timeMs < 0) {
            throw new IllegalArgumentException("Execution time cannot be negative");
        }
        if (speedup < 0) {
            throw new IllegalArgumentException("Speedup cannot be negative");
        }
    }
    
    public String toCsvRow() {
        return String.format("%s,%s,%d,%d,%.3f,%.2f",
                algorithm, distribution, size, threshold, timeMs, speedup);
    }
}