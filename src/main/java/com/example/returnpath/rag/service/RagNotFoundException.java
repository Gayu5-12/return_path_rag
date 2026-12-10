package com.example.returnpath.rag.service;

public class RagNotFoundException extends RuntimeException {
    public RagNotFoundException(String message) {
        super(message);
    }
}
