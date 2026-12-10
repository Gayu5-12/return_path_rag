package com.example.returnpath.rag.embedding;

import java.util.List;

/**
 * Abstraction for Gemini embedding and text generation calls.
 */
public interface GeminiClient {

    List<Double> embedDocument(String title, String content);

    List<Double> embedQuery(String query);

    String generateAnswer(String systemInstruction, String userPrompt);

    boolean isApiKeyConfigured();
}
