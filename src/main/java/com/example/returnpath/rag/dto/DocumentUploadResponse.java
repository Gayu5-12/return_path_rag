package com.example.returnpath.rag.dto;

public record DocumentUploadResponse(
        String message,
        RagDocumentDto document
) {
}
