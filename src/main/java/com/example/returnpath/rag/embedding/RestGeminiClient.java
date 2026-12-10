package com.example.returnpath.rag.embedding;

import com.example.returnpath.rag.config.GeminiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Spring RestClient-based implementation of Google's official Gemini REST API (v1beta).
 */
@Component
public class RestGeminiClient implements GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(RestGeminiClient.class);

    private final RestClient restClient;
    private final GeminiProperties geminiProperties;
    private final ObjectMapper objectMapper;

    public RestGeminiClient(
            RestClient geminiRestClient,
            GeminiProperties geminiProperties,
            ObjectMapper objectMapper
    ) {
        this.restClient = geminiRestClient;
        this.geminiProperties = geminiProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isApiKeyConfigured() {
        String key = geminiProperties.getApi().getKey();
        return key != null && !key.isBlank();
    }

    @Override
    public List<Double> embedDocument(String title, String content) {
        String model = normalizeModelName(geminiProperties.getEmbedding().getModel());
        String formattedText = formatDocumentForEmbedding(model, title, content);
        return callEmbedContent(model, formattedText, "RETRIEVAL_DOCUMENT", title);
    }

    @Override
    public List<Double> embedQuery(String query) {
        String model = normalizeModelName(geminiProperties.getEmbedding().getModel());
        String formattedText = formatQueryForEmbedding(model, query);
        return callEmbedContent(model, formattedText, "RETRIEVAL_QUERY", null);
    }

    @Override
    public String generateAnswer(String systemInstruction, String userPrompt) {
        String apiKey = requireApiKey();
        String model = normalizeModelName(geminiProperties.getGeneration().getModel());

        Map<String, Object> requestBody = new LinkedHashMap<>();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            requestBody.put("system_instruction", Map.of(
                    "parts", List.of(Map.of("text", systemInstruction))
            ));
        }
        requestBody.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userPrompt))
        )));
        requestBody.put("generationConfig", Map.of(
                "temperature", geminiProperties.getGeneration().getTemperature(),
                "maxOutputTokens", geminiProperties.getGeneration().getMaxOutputTokens()
        ));

        String rawJson = executeWithRetry("generateContent", () ->
                restClient.post()
                        .uri("/models/{model}:generateContent", model)
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class)
        );

        return parseGenerationResponse(rawJson);
    }

    private List<Double> callEmbedContent(String model, String text, String taskType, String title) {
        String apiKey = requireApiKey();

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("model", "models/" + model);
        requestBody.put("content", Map.of(
                "parts", List.of(Map.of("text", text))
        ));

        Map<String, Object> config = new LinkedHashMap<>();
        int outputDim = geminiProperties.getEmbedding().getOutputDimensionality();
        if (outputDim > 0) {
            config.put("outputDimensionality", outputDim);
        }
        if (!model.startsWith("gemini-embedding-2")) {
            config.put("taskType", taskType);
            if ("RETRIEVAL_DOCUMENT".equals(taskType) && title != null && !title.isBlank()) {
                config.put("title", title);
            }
        }
        if (!config.isEmpty()) {
            requestBody.put("embedContentConfig", config);
        }

        String rawJson = executeWithRetry("embedContent", () ->
                restClient.post()
                        .uri("/models/{model}:embedContent", model)
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class)
        );

        return parseEmbeddingResponse(rawJson);
    }

    private List<Double> parseEmbeddingResponse(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "GEMINI_EMPTY_RESPONSE",
                    "Gemini embedding API returned an empty response."
            );
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode valuesNode = root.path("embedding").path("values");
            if (!valuesNode.isArray() || valuesNode.isEmpty()) {
                throw new GeminiApiException(
                        HttpStatus.BAD_GATEWAY,
                        "GEMINI_INVALID_EMBEDDING",
                        "Gemini embedding API response did not contain embedding values."
                );
            }
            List<Double> values = new ArrayList<>(valuesNode.size());
            for (JsonNode valNode : valuesNode) {
                values.add(valNode.asDouble());
            }
            return values;
        } catch (GeminiApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "GEMINI_PARSE_ERROR",
                    "Unable to parse Gemini embedding response.",
                    ex
            );
        }
    }

    private String parseGenerationResponse(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "GEMINI_EMPTY_RESPONSE",
                    "Gemini generation API returned an empty response."
            );
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);

            JsonNode blockReason = root.path("promptFeedback").path("blockReason");
            if (!blockReason.isMissingNode() && !blockReason.isNull() && !blockReason.asText().isBlank()) {
                throw new GeminiApiException(
                        HttpStatus.BAD_REQUEST,
                        "GEMINI_CONTENT_BLOCKED",
                        "The request was blocked by Gemini safety filters (" + blockReason.asText() + ")."
                );
            }

            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new GeminiApiException(
                        HttpStatus.BAD_GATEWAY,
                        "GEMINI_NO_CANDIDATES",
                        "Gemini did not return any answer candidates."
                );
            }

            JsonNode parts = candidates.get(0).path("content").path("parts");
            StringBuilder answer = new StringBuilder();
            if (parts.isArray()) {
                for (JsonNode part : parts) {
                    JsonNode textNode = part.path("text");
                    if (textNode.isTextual()) {
                        answer.append(textNode.asText());
                    }
                }
            }

            String finalAnswer = answer.toString().trim();
            if (finalAnswer.isEmpty()) {
                throw new GeminiApiException(
                        HttpStatus.BAD_GATEWAY,
                        "GEMINI_EMPTY_ANSWER",
                        "Gemini returned a candidate with no text content."
                );
            }
            return finalAnswer;
        } catch (GeminiApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new GeminiApiException(
                    HttpStatus.BAD_GATEWAY,
                    "GEMINI_PARSE_ERROR",
                    "Unable to parse Gemini generation response.",
                    ex
            );
        }
    }

    private String executeWithRetry(String operation, Supplier<String> action) {
        int maxAttempts = Math.max(1, geminiProperties.getClient().getMaxRetries());
        long delayMs = Math.max(100L, geminiProperties.getClient().getRetryInitialDelayMs());

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return action.get();
            } catch (RestClientResponseException ex) {
                int statusCode = ex.getStatusCode().value();
                String errorDetail = extractSafeGoogleErrorMessage(ex.getResponseBodyAsString());

                if (isAuthError(statusCode, errorDetail)) {
                    throw new GeminiApiException(
                            HttpStatus.BAD_GATEWAY,
                            "GEMINI_INVALID_API_KEY",
                            "Gemini API authentication failed. Please verify the GEMINI_API_KEY configuration."
                    );
                }

                boolean isQuotaOrRateLimit = statusCode == 429;
                boolean isTransientServer = statusCode == 500 || statusCode == 502 || statusCode == 503 || statusCode == 504;

                if ((isQuotaOrRateLimit || isTransientServer) && attempt < maxAttempts) {
                    log.warn("Gemini {} attempt {}/{} failed with HTTP {}; retrying in {} ms",
                            operation, attempt, maxAttempts, statusCode, delayMs);
                    sleepBackoff(delayMs);
                    delayMs *= 2;
                    continue;
                }

                if (isQuotaOrRateLimit) {
                    throw new GeminiApiException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "GEMINI_QUOTA_EXCEEDED",
                            "Gemini API quota or rate limit exceeded. Please try again later."
                    );
                }

                if (isTransientServer) {
                    throw new GeminiApiException(
                            HttpStatus.BAD_GATEWAY,
                            "GEMINI_UNAVAILABLE",
                            "Gemini API is temporarily unavailable (HTTP " + statusCode + "). Please try again."
                    );
                }

                throw new GeminiApiException(
                        HttpStatus.BAD_GATEWAY,
                        "GEMINI_API_ERROR",
                        "Gemini API request failed (HTTP " + statusCode + ")" +
                                (errorDetail.isEmpty() ? "." : ": " + errorDetail)
                );
            } catch (ResourceAccessException ex) {
                if (attempt < maxAttempts) {
                    log.warn("Gemini {} attempt {}/{} timed out/network error; retrying in {} ms",
                            operation, attempt, maxAttempts, delayMs);
                    sleepBackoff(delayMs);
                    delayMs *= 2;
                    continue;
                }
                throw new GeminiApiException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "GEMINI_TIMEOUT",
                        "Timed out or failed to connect to Gemini API.",
                        ex
                );
            }
        }

        throw new GeminiApiException(
                HttpStatus.BAD_GATEWAY,
                "GEMINI_FAILED",
                "Gemini API request failed after retries."
        );
    }

    private boolean isAuthError(int statusCode, String errorDetail) {
        if (statusCode == 401 || statusCode == 403) {
            return true;
        }
        if (statusCode == 400 && errorDetail != null) {
            String lower = errorDetail.toLowerCase(Locale.ROOT);
            return lower.contains("api key not valid")
                    || lower.contains("api_key_invalid")
                    || lower.contains("invalid api key");
        }
        return false;
    }

    private String extractSafeGoogleErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            String msg = root.path("error").path("message").asText("");
            if (msg.isBlank()) {
                return "";
            }
            // Strip any accidental key echo just in case
            String apiKey = geminiProperties.getApi().getKey();
            if (apiKey != null && !apiKey.isBlank()) {
                msg = msg.replace(apiKey, "[REDACTED]");
            }
            return msg;
        } catch (Exception ignored) {
            return "";
        }
    }

    private void sleepBackoff(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GeminiApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GEMINI_INTERRUPTED",
                    "Gemini API request was interrupted.",
                    ex
            );
        }
    }

    private String requireApiKey() {
        String key = geminiProperties.getApi().getKey();
        if (key == null || key.isBlank()) {
            throw new GeminiApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GEMINI_API_KEY_MISSING",
                    "Gemini API key is not configured. Set the GEMINI_API_KEY environment variable."
            );
        }
        return key.trim();
    }

    private String normalizeModelName(String model) {
        if (model == null || model.isBlank()) {
            throw new GeminiApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "GEMINI_MODEL_MISSING",
                    "Gemini model name is not configured."
            );
        }
        String trimmed = model.trim();
        return trimmed.startsWith("models/") ? trimmed.substring("models/".length()) : trimmed;
    }

    private String formatDocumentForEmbedding(String model, String title, String content) {
        if (model.startsWith("gemini-embedding-2")) {
            String safeTitle = (title == null || title.isBlank()) ? "none" : title.trim();
            return "title: " + safeTitle + " | text: " + content;
        }
        return content;
    }

    private String formatQueryForEmbedding(String model, String query) {
        if (model.startsWith("gemini-embedding-2")) {
            return "task: question answering | query: " + query;
        }
        return query;
    }
}
