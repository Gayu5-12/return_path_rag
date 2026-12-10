package com.example.returnpath.rag.document;

/**
 * Represents a single chunk of text ready for embedding and storage.
 */
public record TextChunk(int chunkIndex, Integer pageNumber, String text) {
}
