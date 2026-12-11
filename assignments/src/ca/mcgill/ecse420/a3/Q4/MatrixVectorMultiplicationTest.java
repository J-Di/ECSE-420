package ca.mcgill.ecse420.a3.Q4;

import java.util.Arrays;
import java.util.concurrent.ForkJoinPool;

public final class MatrixVectorMultiplicationTest {
    private MatrixVectorMultiplicationTest() {
    }

    public static void main(String[] args) throws Exception {
        runExamples("sequential", SequentialMatrixVectorMultiplication::sequential);
        ForkJoinPool pool = new ForkJoinPool(4);
        try {
            runExamples("parallel", (matrix, vector) ->
                    ParallelMatrixVectorMultiplication.parallel(matrix, vector, 1, pool));
        } finally {
            pool.shutdown();
        }
        System.out.println("All matrix-vector examples passed.");
    }

    private static void runExamples(String implementationName, Multiplier multiplier) throws Exception {

        checkExample(implementationName, "2x2", new double[][] { {1, 2}, {3, 4} }, new double[] {5, 6}, new double[] {17, 39}, multiplier);
        checkExample(implementationName, "3x3 with negative values", new double[][] { {2, -1, 3}, {0, 4, 5}, {-2, 1, 0} }, new double[] {1, 2, -1}, new double[] {-3, 3, 0}, multiplier);
        checkExample(implementationName, "1x1", new double[][] { {2.5} }, new double[] {-4}, new double[] {-10}, multiplier);
    }

    private static void checkExample(String implementationName, String name, double[][] matrix, double[] vector, double[] expected, Multiplier multiplier) throws Exception {
        
        double[] actual = multiplier.multiply(matrix, vector);

        if (actual.length != expected.length) {
            throw new AssertionError(name + " returned " + actual.length + " values");
        }

        for (int i = 0; i < expected.length; i++) {

            double tolerance = 1e-9 * Math.max(1.0, Math.abs(expected[i]));

            if (!Double.isFinite(actual[i]) || Math.abs(actual[i] - expected[i]) > tolerance) {
                throw new AssertionError(name + ": expected " + Arrays.toString(expected) + ", got " + Arrays.toString(actual));
            }
        }

        System.out.println(implementationName + " " + name + ": " + Arrays.toString(actual) + " (expected " + Arrays.toString(expected) + ")");
    }

    @FunctionalInterface
    private interface Multiplier {
        double[] multiply(double[][] matrix, double[] vector) throws Exception;
    }
}