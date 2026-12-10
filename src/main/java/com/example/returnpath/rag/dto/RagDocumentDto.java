package com.example.returnpath.rag.dto;

import java.time.LocalDateTime;

public record RagDocumentDto(
        Long id,
        String originalFilename,
        String fileType,
        Long fileSizeBytes,
        String sourceType,
        Integer pageCount,
        Integer chunkCount,
        String status,
        String uploadedBy,
        LocalDateTime uploadedAt,
        LocalDateTime updatedAt
) {
}
