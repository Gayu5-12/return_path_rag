package com.example.returnpath.rag.dto;

import java.util.List;

public record FolderIngestResponse(
        String directory,
        int processedCount,
        int skippedCount,
        int failedCount,
        List<FolderIngestItemResult> items
) {
}
