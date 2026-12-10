package com.example.returnpath.rag.embedding;

import org.springframework.http.HttpStatus;

/**
 * Exception raised when communicating with the Google Gemini REST API fails.
 */
public class GeminiApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public GeminiApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public GeminiApiException(HttpStatus status, String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
