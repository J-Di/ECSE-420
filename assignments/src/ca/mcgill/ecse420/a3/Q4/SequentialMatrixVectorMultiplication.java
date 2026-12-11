package ca.mcgill.ecse420.a3.Q4;

import java.util.Objects;

public final class SequentialMatrixVectorMultiplication {

    private SequentialMatrixVectorMultiplication() {
    }

    public static double[] sequential(double[][] matrix, double[] vector) {

        int matrixSize = validateInputs(matrix, vector); // Calls helper function to validate inputs and get the matrix size
        double[] result = new double[matrixSize];

        for (int row = 0; row < matrixSize; row++) { // Iterates through each row of the matrix

            double dotProduct = 0.0;

            for (int column = 0; column < matrixSize; column++) { // Iterates through each column of the matrix

                dotProduct += matrix[row][column] * vector[column]; // Computes the dot product of the row and the vector

            }
            result[row] = dotProduct;
        }
        return result; // Returns the result of the matrix-vector multiplication
    }

    // Helper function which validates the inputs and returns the size of the matrix
    private static int validateInputs(double[][] matrix, double[] vector) {

        Objects.requireNonNull(matrix, "matrix");
        Objects.requireNonNull(vector, "vector");

        int matrixSize = matrix.length;

        if (vector.length != matrixSize) { // Validates that the vector length matches the matrix size
            throw new IllegalArgumentException("vector length must equal the matrix size");
        }

        for (int row = 0; row < matrixSize; row++) { // Validates that the matrix is square

            if (matrix[row] == null || matrix[row].length != matrixSize) {
                throw new IllegalArgumentException("matrix must be square");
            }

        }
        return matrixSize; // Returns the size of the matrix
    }
}