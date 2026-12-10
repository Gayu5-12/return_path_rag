package com.example.returnpath.rag.document;

import com.example.returnpath.rag.config.RagProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextChunkerTest {

    @Test
    void splitsLongTextWithOverlapAndPreservesPageNumbers() {
        RagProperties props = new RagProperties();
        props.getChunking().setChunkSize(60);
        props.getChunking().setChunkOverlap(15);

        TextChunker chunker = new TextChunker(props);
        ExtractedDocument doc = new ExtractedDocument(
                "return_policy.pdf",
                "PDF",
                2,
                List.of(
                        new ExtractedPage(1, "Customers may return electronics within 30 days. Original accessories must be included in the box."),
                        new ExtractedPage(2, "Refunds are processed within 5 business days after warehouse inspection.")
                )
        );

        List<TextChunk> chunks = chunker.chunk(doc);

        assertTrue(chunks.size() >= 3);
        assertEquals(0, chunks.get(0).chunkIndex());
        assertEquals(1, chunks.get(0).pageNumber());
        assertEquals(chunks.size() - 1, chunks.get(chunks.size() - 1).chunkIndex());
        assertEquals(2, chunks.get(chunks.size() - 1).pageNumber());
    }
}
