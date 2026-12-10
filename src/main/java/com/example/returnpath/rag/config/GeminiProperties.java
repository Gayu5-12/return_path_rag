package com.example.returnpath.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Centralized configuration properties for Google Gemini REST API integration.
 */
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    private final Api api = new Api();
    private final Embedding embedding = new Embedding();
    private final Generation generation = new Generation();
    private final Client client = new Client();

    public Api getApi() {
        return api;
    }

    public Embedding getEmbedding() {
        return embedding;
    }

    public Generation getGeneration() {
        return generation;
    }

    public Client getClient() {
        return client;
    }

    public static class Api {
        private String key = "";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }
    }

    public static class Embedding {
        private String model = "gemini-embedding-2";
        private int outputDimensionality = 768;

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public int getOutputDimensionality() {
            return outputDimensionality;
        }

        public void setOutputDimensionality(int outputDimensionality) {
            this.outputDimensionality = outputDimensionality;
        }
    }

    public static class Generation {
        private String model = "gemini-4-hydrogen";
        private double temperature = 0.2;
        private int maxOutputTokens = 1024;

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public double getTemperature() {
            return temperature;
        }

        public void setTemperature(double temperature) {
            this.temperature = temperature;
        }

        public int getMaxOutputTokens() {
            return maxOutputTokens;
        }

        public void setMaxOutputTokens(int maxOutputTokens) {
            this.maxOutputTokens = maxOutputTokens;
        }
    }

    public static class Client {
        private int connectTimeoutMs = 10000;
        private int readTimeoutMs = 45000;
        private int maxRetries = 3;
        private long retryInitialDelayMs = 1000;

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public long getRetryInitialDelayMs() {
            return retryInitialDelayMs;
        }

        public void setRetryInitialDelayMs(long retryInitialDelayMs) {
            this.retryInitialDelayMs = retryInitialDelayMs;
        }
    }
}
