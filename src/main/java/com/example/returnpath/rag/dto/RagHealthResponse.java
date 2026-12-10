package com.example.returnpath.rag.dto;

public record RagHealthResponse(
        String status,
        boolean apiKeyConfigured,
        String embeddingModel,
        String generationModel,
        long indexedDocuments,
        long indexedChunks,
        String knowledgeBaseDir
) {
}
