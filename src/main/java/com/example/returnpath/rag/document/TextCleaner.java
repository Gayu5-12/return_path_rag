package com.example.returnpath.rag.document;

/**
 * Normalizes extracted document text by removing control artifacts and excessive whitespace.
 */
public final class TextCleaner {

    private TextCleaner() {
    }

    public static String clean(String rawText) {
        if (rawText == null || rawText.isEmpty()) {
            return "";
        }

        // Remove UTF-8 BOM, null bytes, and normalize line endings
        String normalized = rawText
                .replace("\uFEFF", "")
                .replace("\u0000", "")
                .replace("\r\n", "\n")
                .replace('\r', '\n');

        // Collapse horizontal whitespace on each line while preserving paragraph structure
        String[] lines = normalized.split("\n", -1);
        StringBuilder sb = new StringBuilder(normalized.length());
        int consecutiveBlankLines = 0;

        for (String line : lines) {
            String cleanedLine = line
                    .replace('\u00A0', ' ')
                    .replaceAll("[ \\t\\x0B\\f]+", " ")
                    .trim();

            if (cleanedLine.isEmpty()) {
                consecutiveBlankLines++;
                if (consecutiveBlankLines == 1 && sb.length() > 0) {
                    sb.append("\n\n");
                }
            } else {
                if (consecutiveBlankLines == 0 && sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(cleanedLine);
                consecutiveBlankLines = 0;
            }
        }

        return sb.toString().trim();
    }
}
