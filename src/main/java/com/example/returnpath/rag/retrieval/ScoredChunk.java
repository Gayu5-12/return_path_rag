package com.example.returnpath.rag.retrieval;

import com.example.returnpath.rag.entity.RagDocumentChunk;

/**
 * Internal pair of a persisted chunk and its cosine similarity score against a query.
 */
public record ScoredChunk(RagDocumentChunk chunk, double score) {
}
