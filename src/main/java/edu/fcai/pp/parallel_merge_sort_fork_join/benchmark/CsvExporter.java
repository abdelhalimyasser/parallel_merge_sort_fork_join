package edu.fcai.pp.parallel_merge_sort_fork_join.benchmark;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class CsvExporter {

    private static final String HEADER = "algorithm,distribution,size,threshold,timeMs,speedup";

    private CsvExporter() {}

    public static void export(List<BenchmarkResult> results, Path outputPath) throws IOException {
        
        if (results == null || outputPath == null) {
            throw new IllegalArgumentException("Results and output path cannot be null");
        }

        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath)) {
            writer.write(HEADER);
            writer.newLine();

            for (BenchmarkResult result : results) {
                if (result != null) {
                    writer.write(result.toCsvRow());
                    writer.newLine();
                }
            }
        }
    }
}