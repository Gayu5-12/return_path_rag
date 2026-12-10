package com.example.returnpath.rag.retrieval;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * Serializes and deserializes embedding vectors to/from JSON strings stored in MySQL.
 */
@Component
public class VectorSerializer {

    private static final TypeReference<List<Double>> DOUBLE_LIST_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public VectorSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toJson(List<Double> vector) {
        if (vector == null || vector.isEmpty()) {
            throw new IllegalArgumentException("Embedding vector cannot be null or empty.");
        }
        return objectMapper.writeValueAsString(vector);
    }

    public double[] fromJson(String json) {
        if (json == null || json.isBlank()) {
            return new double[0];
        }
        try {
            List<Double> values = objectMapper.readValue(json, DOUBLE_LIST_TYPE);
            if (values == null || values.isEmpty()) {
                return new double[0];
            }
            double[] result = new double[values.size()];
            for (int i = 0; i < values.size(); i++) {
                Double val = values.get(i);
                if (val == null || !Double.isFinite(val)) {
                    return new double[0];
                }
                result[i] = val;
            }
            return result;
        } catch (Exception ex) {
            return new double[0];
        }
    }
}
