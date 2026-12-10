package com.example.returnpath.rag.dto;

public record SourceCitationDto(
        Long documentId,
        String filename,
        String fileType,
        Integer pageNumber,
        Integer chunkIndex,
        double similarityScore,
        String excerpt
) {
}
