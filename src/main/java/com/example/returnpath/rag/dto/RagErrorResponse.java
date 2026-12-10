package com.example.returnpath.rag.dto;

import java.time.LocalDateTime;

public record RagErrorResponse(
        int status,
        String error,
        String message,
        LocalDateTime timestamp
) {
}
