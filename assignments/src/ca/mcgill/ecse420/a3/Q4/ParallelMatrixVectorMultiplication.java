package ca.mcgill.ecse420.a3.Q4;

import java.util.Objects;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.RecursiveTask;

public final class ParallelMatrixVectorMultiplication {

    private static final int DOT_PRODUCT_THRESHOLD = 256; // Maximum columns computed directly by one dot-product task

    private ParallelMatrixVectorMultiplication() {
    }

    public static double[] parallel(double[][] matrix, double[] vector) {

        // Uses the default threshold and the shared pool of worker threads
        // Standardises the inputs to match the sequential implementation for easier testing and comparison
        return parallel(matrix, vector, DOT_PRODUCT_THRESHOLD, ForkJoinPool.commonPool());

    }

    public static double[] parallel(double[][] matrix, double[] vector, int dotProductThreshold, ForkJoinPool pool) {

        // Rejects a missing input or worker pool
        Objects.requireNonNull(matrix, "matrix");
        Objects.requireNonNull(vector, "vector");
        Objects.requireNonNull(pool, "pool");

        if (dotProductThreshold <= 0) { // At least one column must be computed by each task
            throw new IllegalArgumentException("dot-product threshold must be positive");
        }

        int matrixSize = matrix.length;

        if (vector.length != matrixSize) { // Checks that the vector is of the same size as the matrix
            throw new IllegalArgumentException("vector length must equal the matrix size");
        }

        double[] result = new double[matrixSize];
        pool.invoke(new RowTask(matrix, vector, result, 0, matrixSize, dotProductThreshold)); // Waits for all row results

        return result;
    }

    // Splits the matrix rows into independent tasks that write to different result entries
    private static final class RowTask extends RecursiveAction {

        private final double[][] matrix;
        private final double[] vector;
        private final double[] result; // Each task writes to a different entry and the total is calculated by the parent task
        private final int firstRow;
        private final int lastRow;
        private final int dotProductThreshold;

        private RowTask(double[][] matrix, double[] vector, double[] result, int firstRow, int lastRow, int dotProductThreshold) {
            this.matrix = matrix;
            this.vector = vector;
            this.result = result;
            this.firstRow = firstRow;
            this.lastRow = lastRow;
            this.dotProductThreshold = dotProductThreshold;
        }

        @Override
        protected void compute() {

            int rowCount = lastRow - firstRow; // The task owns rows from firstRow up to but not including lastRow

            if (rowCount == 0) { // An empty matrix has no rows to compute
                return;
            }

            if (rowCount == 1) { // A single row is ready for its dot-product calculation

                double[] matrixRow = matrix[firstRow];

                if (matrixRow == null || matrixRow.length != vector.length) { // Checks that this row has the required size
                    throw new IllegalArgumentException("matrix must be square");
                }

                result[firstRow] = new DotProductTask(matrixRow, vector, 0, vector.length, dotProductThreshold).compute(); // Stores this row's result
                return;
            }

            int middleRow = firstRow + rowCount / 2; // Divides the remaining rows into two groups until each group has one row

            RowTask left = new RowTask(matrix, vector, result, firstRow, middleRow, dotProductThreshold);
            RowTask right = new RowTask(matrix, vector, result, middleRow, lastRow, dotProductThreshold);

            left.fork(); // Makes the left group available to another worker
            right.compute(); // Computes the right group on the current worker
            left.join(); // Waits until the left group has finished
        }
    }

    // Splits one row's dot product into smaller sums that can be computed in parallel
    private static final class DotProductTask extends RecursiveTask<Double> {

        private final double[] matrixRow;
        private final double[] vector;
        private final int firstColumn;
        private final int lastColumn;
        private final int threshold;

        private DotProductTask(double[] matrixRow, double[] vector, int firstColumn, int lastColumn, int threshold) {
            this.matrixRow = matrixRow;
            this.vector = vector;
            this.firstColumn = firstColumn;
            this.lastColumn = lastColumn;
            this.threshold = threshold;
        }

        @Override
        protected Double compute() {

            int columnCount = lastColumn - firstColumn; // Columns from firstColumn up to but not including lastColumn

            if (columnCount <= threshold) { // Small enough to calculate directly without creating more tasks

                double sum = 0.0;

                for (int column = firstColumn; column < lastColumn; column++) { // Iterates through each column of the row and vector to compute the dot product
                    sum += matrixRow[column] * vector[column]; // Adds one product to this partial sum
                }

                return sum;
            }

            int middleColumn = firstColumn + columnCount / 2; // Divides the remaining products into two groups

            DotProductTask left = new DotProductTask(matrixRow, vector, firstColumn, middleColumn, threshold);
            DotProductTask right = new DotProductTask(matrixRow, vector, middleColumn, lastColumn, threshold);

            left.fork(); // Makes the left partial sum available to another worker
            double rightSum = right.compute(); // Computes the right partial sum on this worker
            return left.join() + rightSum; // Waits for the left sum and combines the two results
        }
    }
}
