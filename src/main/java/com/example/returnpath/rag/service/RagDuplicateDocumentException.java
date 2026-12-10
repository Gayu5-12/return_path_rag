package com.example.returnpath.rag.service;

public class RagDuplicateDocumentException extends RuntimeException {
    public RagDuplicateDocumentException(String message) {
        super(message);
    }
}
