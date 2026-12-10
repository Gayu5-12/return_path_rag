package com.example.returnpath.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for RAG document ingestion, chunking, and retrieval.
 */
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    private final KnowledgeBase knowledgeBase = new KnowledgeBase();
    private final Chunking chunking = new Chunking();
    private final Retrieval retrieval = new Retrieval();
    private final Upload upload = new Upload();

    public KnowledgeBase getKnowledgeBase() {
        return knowledgeBase;
    }

    public Chunking getChunking() {
        return chunking;
    }

    public Retrieval getRetrieval() {
        return retrieval;
    }

    public Upload getUpload() {
        return upload;
    }

    public static class KnowledgeBase {
        private String dir = "knowledge-base";

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }
    }

    public static class Chunking {
        private int chunkSize = 800;
        private int chunkOverlap = 150;

        public int getChunkSize() {
            return chunkSize;
        }

        public void setChunkSize(int chunkSize) {
            this.chunkSize = chunkSize;
        }

        public int getChunkOverlap() {
            return chunkOverlap;
        }

        public void setChunkOverlap(int chunkOverlap) {
            this.chunkOverlap = chunkOverlap;
        }
    }

    public static class Retrieval {
        private int topK = 5;
        private double similarityThreshold = 0.45;

        public int getTopK() {
            return topK;
        }

        public void setTopK(int topK) {
            this.topK = topK;
        }

        public double getSimilarityThreshold() {
            return similarityThreshold;
        }

        public void setSimilarityThreshold(double similarityThreshold) {
            this.similarityThreshold = similarityThreshold;
        }
    }

    public static class Upload {
        private long maxFileSizeBytes = 20L * 1024 * 1024;

        public long getMaxFileSizeBytes() {
            return maxFileSizeBytes;
        }

        public void setMaxFileSizeBytes(long maxFileSizeBytes) {
            this.maxFileSizeBytes = maxFileSizeBytes;
        }
    }
}
