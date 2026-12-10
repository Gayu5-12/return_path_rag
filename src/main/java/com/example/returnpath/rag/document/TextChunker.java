package com.example.returnpath.rag.document;

import com.example.returnpath.rag.config.RagProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits extracted document pages into overlapping chunks while respecting natural text boundaries.
 */
@Component
public class TextChunker {

    private final RagProperties ragProperties;

    public TextChunker(RagProperties ragProperties) {
        this.ragProperties = ragProperties;
    }

    public List<TextChunk> chunk(ExtractedDocument document) {
        int chunkSize = ragProperties.getChunking().getChunkSize();
        int chunkOverlap = ragProperties.getChunking().getChunkOverlap();
        return chunk(document.pages(), chunkSize, chunkOverlap);
    }

    public List<TextChunk> chunk(List<ExtractedPage> pages, int chunkSize, int chunkOverlap) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be greater than 0");
        }
        if (chunkOverlap < 0 || chunkOverlap >= chunkSize) {
            throw new IllegalArgumentException("chunkOverlap must be >= 0 and less than chunkSize");
        }
        if (pages == null || pages.isEmpty()) {
            return List.of();
        }

        List<TextChunk> result = new ArrayList<>();
        int chunkIndex = 0;

        for (ExtractedPage page : pages) {
            String text = page.text();
            if (text == null || text.isBlank()) {
                continue;
            }
            List<String> pageChunks = splitSingleText(text.trim(), chunkSize, chunkOverlap);
            for (String chunkText : pageChunks) {
                result.add(new TextChunk(chunkIndex++, page.pageNumber(), chunkText));
            }
        }

        return result;
    }

    private List<String> splitSingleText(String text, int chunkSize, int chunkOverlap) {
        List<String> chunks = new ArrayList<>();
        int length = text.length();
        if (length <= chunkSize) {
            chunks.add(text);
            return chunks;
        }

        int start = 0;
        while (start < length) {
            int maxEnd = Math.min(start + chunkSize, length);
            int end = maxEnd;

            if (maxEnd < length) {
                end = findPreferredBreak(text, start, maxEnd);
            }

            String piece = text.substring(start, end).trim();
            if (!piece.isEmpty()) {
                chunks.add(piece);
            }

            if (end >= length) {
                break;
            }

            int nextStart = Math.max(end - chunkOverlap, start + 1);
            // Advance past any leading whitespace so chunks start cleanly
            while (nextStart < length && Character.isWhitespace(text.charAt(nextStart))) {
                nextStart++;
            }
            start = nextStart;
        }

        return chunks;
    }

    private int findPreferredBreak(String text, int start, int maxEnd) {
        int minAcceptable = start + Math.max(1, (maxEnd - start) / 2);

        // 1. Prefer paragraph boundary
        int paragraphBreak = text.lastIndexOf("\n\n", maxEnd);
        if (paragraphBreak >= minAcceptable) {
            return paragraphBreak;
        }

        // 2. Prefer newline
        int lineBreak = text.lastIndexOf('\n', maxEnd);
        if (lineBreak >= minAcceptable) {
            return lineBreak;
        }

        // 3. Prefer sentence boundary
        int sentenceBreak = Math.max(
                text.lastIndexOf(". ", maxEnd),
                Math.max(text.lastIndexOf("? ", maxEnd), text.lastIndexOf("! ", maxEnd))
        );
        if (sentenceBreak >= minAcceptable) {
            return sentenceBreak + 1;
        }

        // 4. Prefer word boundary
        int spaceBreak = text.lastIndexOf(' ', maxEnd);
        if (spaceBreak >= minAcceptable) {
            return spaceBreak;
        }

        return maxEnd;
    }
}
