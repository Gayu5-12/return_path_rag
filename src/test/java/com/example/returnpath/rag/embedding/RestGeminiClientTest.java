package com.example.returnpath.rag.embedding;

import com.example.returnpath.rag.config.GeminiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class RestGeminiClientTest {

    private GeminiProperties properties;
    private MockRestServiceServer server;
    private RestGeminiClient client;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.getApi().setKey("test-gemini-key");
        properties.getApi().setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        properties.getEmbedding().setModel("gemini-embedding-2");
        properties.getEmbedding().setOutputDimensionality(3);
        properties.getGeneration().setModel("gemini-4-hydrogen");
        properties.getClient().setMaxRetries(2);
        properties.getClient().setRetryInitialDelayMs(10);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getApi().getBaseUrl());
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestGeminiClient(builder.build(), properties, new ObjectMapper());
    }

    @Test
    void embedsDocumentSuccessfully() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[0.1,0.2,0.3]}}", MediaType.APPLICATION_JSON));

        List<Double> result = client.embedDocument("policy.pdf", "30 day return window");

        assertEquals(List.of(0.1, 0.2, 0.3), result);
        server.verify();
    }

    @Test
    void retriesTransient503AndSucceeds() {
        server.expect(times(1), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(times(1), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent"))
                .andRespond(withSuccess(
                        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Returns are accepted within 30 days.\"}]}}]}",
                        MediaType.APPLICATION_JSON
                ));

        String answer = client.generateAnswer("System rules", "What is the return window?");

        assertEquals("Returns are accepted within 30 days.", answer);
        server.verify();
    }

    @Test
    void throwsClearErrorOnInvalidApiKeyWithoutLeakingKey() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"API key not valid. Please pass a valid API key. test-gemini-key\"}}"));

        GeminiApiException ex = assertThrows(
                GeminiApiException.class,
                () -> client.embedQuery("hello")
        );

        assertEquals("GEMINI_INVALID_API_KEY", ex.getErrorCode());
        assertFalse(ex.getMessage().contains("test-gemini-key"));
    }

    @Test
    void throwsClearQuotaErrorOn429() {
        server.expect(times(2), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Quota exceeded\"}}"));

        GeminiApiException ex = assertThrows(
                GeminiApiException.class,
                () -> client.generateAnswer("sys", "user")
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertEquals("GEMINI_QUOTA_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void throwsServiceUnavailableWhenApiKeyMissing() {
        properties.getApi().setKey("");

        GeminiApiException ex = assertThrows(
                GeminiApiException.class,
                () -> client.embedQuery("hello")
        );
        assertEquals("GEMINI_API_KEY_MISSING", ex.getErrorCode());
    }
}
