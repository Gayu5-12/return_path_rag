package com.example.returnpath.rag.dto;

public record FolderIngestItemResult(
        String filename,
        String status,
        String message,
        int chunkCount
) {
}
