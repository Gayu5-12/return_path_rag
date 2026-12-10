package com.example.returnpath.rag.service;

public class RagUnauthorizedException extends RuntimeException {
    public RagUnauthorizedException(String message) {
        super(message);
    }
}
