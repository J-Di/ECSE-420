package ca.mcgill.ecse420.a3.Q4;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ForkJoinPool;

public final class MatrixVectorMultiplicationBenchmark {

    private static final int MATRIX_SIZE = 4000;
    private static final int TRIALS = 5;
    private static final int[] THRESHOLD_CANDIDATES = {100, 250, 500, 1000, 2000}; // Controls dot-product task sizes, in terms defining the number of tasks

    private MatrixVectorMultiplicationBenchmark() {
    }

    public static void main(String[] args) {

        Random random = new Random(420); // Reuses the same generated input on every program run
        double[][] matrix = new double[MATRIX_SIZE][MATRIX_SIZE];
        double[] vector = new double[MATRIX_SIZE];

        for (int column = 0; column < MATRIX_SIZE; column++) { // Fills the vector 
            vector[column] = random.nextDouble() - 0.5; // Fills the vector with random values between -0.5 and 0.5, to have both positive and negative values
        }

        for (int row = 0; row < MATRIX_SIZE; row++) { // Fills each row of the matrix
            for (int column = 0; column < MATRIX_SIZE; column++) {
                matrix[row][column] = random.nextDouble() - 0.5; // Fills the matrix with random values between -0.5 and 0.5, to have both positive and negative values
            }
        }

        SequentialMeasurement sequential = measureSequential(matrix, vector); // Times the sequential method first
        double[] expected = sequential.result();
        long sequentialNanos = sequential.averageNanos();
        System.out.printf(Locale.US, "Matrix: %d x %d; timed trials: %d%n", MATRIX_SIZE, MATRIX_SIZE, TRIALS);
        System.out.printf(Locale.US, "Sequential average: %.3f ms%n", toMillis(sequentialNanos));
        
        System.out.println("workers,threshold,estimated_tasks,parallel_avg_ms,speedup");

        for (int workers : workerCounts(Runtime.getRuntime().availableProcessors())) { // Tries several pool sizes
            
            long bestNanos = Long.MAX_VALUE;
            int bestThreshold = 0;
            long bestTaskCount = 0;

            for (int threshold : thresholds(MATRIX_SIZE)) { // Changes how many dot-product tasks are created

                ForkJoinPool pool = new ForkJoinPool(workers); // Reuses this pool across all trials for one setting
                long parallelNanos;

                try {
                    parallelNanos = measureParallel(matrix, vector, expected, threshold, pool);
                } finally {
                    pool.shutdown(); // Releases the worker threads after this setting is measured
                }

                long taskCount = countTasks(MATRIX_SIZE, threshold);
                double speedup = (double) sequentialNanos / parallelNanos; // Speedup equals Sequential average divided by parallel average
                System.out.printf(Locale.US, "%d,%d,%d,%.3f,%.3f%n", workers, threshold, taskCount, toMillis(parallelNanos), speedup);

                if (parallelNanos < bestNanos) { // Keeps the fastest tested threshold for this worker count
                    bestNanos = parallelNanos;
                    bestThreshold = threshold;
                    bestTaskCount = taskCount;
                }
            }

            System.out.printf(Locale.US, "Best result with %d workers: threshold=%d, tasks=%d, parallel average=%.3f ms, speedup=%.3f%n", workers, bestThreshold, bestTaskCount, toMillis(bestNanos), (double) sequentialNanos / bestNanos);
        }
    }

    // Measures the sequential method call, then checks the output outside the timed section
    private static SequentialMeasurement measureSequential(double[][] matrix, double[] vector) {

        long totalNanos = 0;
        double[] expected = null;

        for (int run = 0; run < TRIALS; run++) {

            long start = System.nanoTime();
            double[] actual = SequentialMatrixVectorMultiplication.sequential(matrix, vector);
            totalNanos += System.nanoTime() - start;

            if (expected == null) { // The first timed result becomes the reference for later checks
                expected = actual;
            } else {
                checkResult(expected, actual);
            }
        }
        return new SequentialMeasurement(totalNanos / TRIALS, expected); // Arithmetic average of the timed runs
    }

    // Measures the parallel method with one threshold and one reusable worker pool
    private static long measureParallel(double[][] matrix, double[] vector, double[] expected, int threshold, ForkJoinPool pool) {

        long totalNanos = 0;

        for (int run = 0; run < TRIALS; run++) {

            long start = System.nanoTime();
            double[] actual = ParallelMatrixVectorMultiplication.parallel(matrix, vector, threshold, pool);
            totalNanos += System.nanoTime() - start;

            checkResult(expected, actual); // Verifies correctness after the timer has stopped
        }
        return totalNanos / TRIALS;
    }

    // Allows small rounding differences because the parallel reduction adds terms in another order
    private static void checkResult(double[] expected, double[] actual) {

        if (actual.length != expected.length) {
            throw new AssertionError("result length should equal sequential result");
        }

        for (int row = 0; row < expected.length; row++) {

            double tolerance = 1e-9 * Math.max(1.0, Math.abs(expected[row]));

            if (!Double.isFinite(actual[row]) || Math.abs(actual[row] - expected[row]) > tolerance) {
                throw new AssertionError("result differs at row " + row + ": expected " + expected[row] + ", got " + actual[row]);
            }
        }
    }

    private static double toMillis(long nanoseconds) {
        return nanoseconds / 1_000_000.0;
    }

    // Tests powers of two up to the available processor count, including the full count
    private static List<Integer> workerCounts(int availableProcessors) {

        Set<Integer> counts = new LinkedHashSet<>();

        for (int workers = 1; workers <= availableProcessors; workers *= 2) { // Tests 1, 2, 4, 8, and 11 (The max number of workers on my machine)
            counts.add(workers);
        }

        counts.add(availableProcessors);
        return new ArrayList<>(counts);
    }

    // Adds a threshold equal to the row length to test a dot product without column splitting
    private static List<Integer> thresholds(int matrixSize) {

        Set<Integer> values = new LinkedHashSet<>();

        for (int threshold : THRESHOLD_CANDIDATES) {
            if (threshold < matrixSize) {
                values.add(threshold);
            }
        }

        values.add(matrixSize);
        return new ArrayList<>(values);
    }

    // Counts row tasks and dot-product tasks created by the recursive implementation
    private static long countTasks(int matrixSize, int threshold) {

        long rowTasks = 2L * matrixSize - 1;
        long dotProductTasks = (long) matrixSize * countDotProductTasks(matrixSize, threshold);

        return rowTasks + dotProductTasks;
    }

    // Each split creates a parent task and two smaller dot-product tasks
    private static long countDotProductTasks(int columns, int threshold) {

        if (columns <= threshold) {
            return 1;
        }

        int leftColumns = columns / 2;
        return 1 + countDotProductTasks(leftColumns, threshold) + countDotProductTasks(columns - leftColumns, threshold);
    }

    private record SequentialMeasurement(long averageNanos, double[] result) {
    }
}
