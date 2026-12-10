package com.example.returnpath.rag.document;

import java.util.List;

/**
 * Structured extraction output preserving document type and page-level text segments.
 */
public record ExtractedDocument(
        String filename,
        String fileType,
        Integer pageCount,
        List<ExtractedPage> pages
) {
}
