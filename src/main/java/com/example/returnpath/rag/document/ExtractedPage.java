package com.example.returnpath.rag.document;

/**
 * Represents extracted and cleaned text from a single document page (or logical section).
 */
public record ExtractedPage(Integer pageNumber, String text) {
}
