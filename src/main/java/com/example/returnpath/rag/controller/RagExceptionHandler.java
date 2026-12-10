package com.example.returnpath.rag.controller;

import com.example.returnpath.rag.dto.RagErrorResponse;
import com.example.returnpath.rag.embedding.GeminiApiException;
import com.example.returnpath.rag.service.RagBadRequestException;
import com.example.returnpath.rag.service.RagDuplicateDocumentException;
import com.example.returnpath.rag.service.RagForbiddenException;
import com.example.returnpath.rag.service.RagNotFoundException;
import com.example.returnpath.rag.service.RagUnauthorizedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.LocalDateTime;

/**
 * Scoped exception handler for RAG endpoints so existing controllers keep their exact behavior.
 */
@RestControllerAdvice(assignableTypes = RagController.class)
public class RagExceptionHandler {

    @ExceptionHandler(RagBadRequestException.class)
    public ResponseEntity<RagErrorResponse> handleBadRequest(RagBadRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage());
    }

    @ExceptionHandler({
            MaxUploadSizeExceededException.class,
            MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<RagErrorResponse> handleUploadBindingError(Exception ex) {
        String message = ex instanceof MaxUploadSizeExceededException
                ? "Uploaded file exceeds the maximum allowed size."
                : ex instanceof HttpMessageNotReadableException
                ? "Invalid or malformed JSON request body."
                : "A valid file parameter ('file') is required.";
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    @ExceptionHandler(RagUnauthorizedException.class)
    public ResponseEntity<RagErrorResponse> handleUnauthorized(RagUnauthorizedException ex) {
        return build(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", ex.getMessage());
    }

    @ExceptionHandler(RagForbiddenException.class)
    public ResponseEntity<RagErrorResponse> handleForbidden(RagForbiddenException ex) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage());
    }

    @ExceptionHandler(RagNotFoundException.class)
    public ResponseEntity<RagErrorResponse> handleNotFound(RagNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(RagDuplicateDocumentException.class)
    public ResponseEntity<RagErrorResponse> handleDuplicate(RagDuplicateDocumentException ex) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_DOCUMENT", ex.getMessage());
    }

    @ExceptionHandler(GeminiApiException.class)
    public ResponseEntity<RagErrorResponse> handleGeminiError(GeminiApiException ex) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<RagErrorResponse> handleUnexpected(Exception ex) {
        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "An unexpected error occurred while processing the RAG request."
        );
    }

    private ResponseEntity<RagErrorResponse> build(HttpStatus status, String error, String message) {
        return ResponseEntity.status(status)
                .body(new RagErrorResponse(status.value(), error, message, LocalDateTime.now()));
    }
}
