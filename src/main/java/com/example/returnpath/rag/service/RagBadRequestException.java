package com.example.returnpath.rag.service;

public class RagBadRequestException extends RuntimeException {
    public RagBadRequestException(String message) {
        super(message);
    }
}
