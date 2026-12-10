package com.example.returnpath.rag.retrieval;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Computes cosine similarity between embedding vectors while safely handling
 * null, empty, non-finite, zero-norm, and mismatched-dimension vectors.
 */
@Component
public class CosineSimilarityCalculator {

    public double cosineSimilarity(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || b.length == 0 || a.length != b.length) {
            return 0.0;
        }

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (int i = 0; i < a.length; i++) {
            double va = a[i];
            double vb = b[i];
            if (!Double.isFinite(va) || !Double.isFinite(vb)) {
                return 0.0;
            }
            dotProduct += va * vb;
            normA += va * va;
            normB += vb * vb;
        }

        if (normA <= 0.0 || normB <= 0.0) {
            return 0.0;
        }

        double denominator = Math.sqrt(normA) * Math.sqrt(normB);
        if (!Double.isFinite(denominator) || denominator <= 0.0) {
            return 0.0;
        }

        double score = dotProduct / denominator;
        if (!Double.isFinite(score)) {
            return 0.0;
        }
        return Math.max(-1.0, Math.min(1.0, score));
    }

    public double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty() || a.size() != b.size()) {
            return 0.0;
        }
        double[] arrA = new double[a.size()];
        double[] arrB = new double[b.size()];
        for (int i = 0; i < a.size(); i++) {
            Double va = a.get(i);
            Double vb = b.get(i);
            if (va == null || vb == null) {
                return 0.0;
            }
            arrA[i] = va;
            arrB[i] = vb;
        }
        return cosineSimilarity(arrA, arrB);
    }
}
