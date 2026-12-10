package com.example.returnpath.rag.retrieval;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CosineSimilarityCalculatorTest {

    private final CosineSimilarityCalculator calculator = new CosineSimilarityCalculator();

    @Test
    void computesExpectedSimilarityForIdenticalOrthogonalAndOppositeVectors() {
        assertEquals(1.0, calculator.cosineSimilarity(new double[]{1.0, 2.0, 3.0}, new double[]{2.0, 4.0, 6.0}), 1e-6);
        assertEquals(0.0, calculator.cosineSimilarity(new double[]{1.0, 0.0}, new double[]{0.0, 1.0}), 1e-6);
        assertEquals(-1.0, calculator.cosineSimilarity(new double[]{1.0, -1.0}, new double[]{-1.0, 1.0}), 1e-6);
    }

    @Test
    void handlesInvalidEmptyZeroNormAndMismatchedVectorsSafely() {
        assertEquals(0.0, calculator.cosineSimilarity((double[]) null, new double[]{1.0}));
        assertEquals(0.0, calculator.cosineSimilarity(new double[0], new double[0]));
        assertEquals(0.0, calculator.cosineSimilarity(new double[]{1.0, 2.0}, new double[]{1.0}));
        assertEquals(0.0, calculator.cosineSimilarity(new double[]{0.0, 0.0}, new double[]{1.0, 2.0}));
        assertEquals(0.0, calculator.cosineSimilarity(new double[]{Double.NaN, 1.0}, new double[]{1.0, 1.0}));
    }
}
