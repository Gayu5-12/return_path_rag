package com.example.returnpath.rag.service;

public class RagForbiddenException extends RuntimeException {
    public RagForbiddenException(String message) {
        super(message);
    }
}
