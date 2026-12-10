package com.example.returnpath.rag.controller;

import com.example.returnpath.entity.User;
import com.example.returnpath.rag.dto.DocumentUploadResponse;
import com.example.returnpath.rag.dto.FolderIngestResponse;
import com.example.returnpath.rag.dto.RagAskRequest;
import com.example.returnpath.rag.dto.RagAskResponse;
import com.example.returnpath.rag.dto.RagDocumentDto;
import com.example.returnpath.rag.dto.RagHealthResponse;
import com.example.returnpath.rag.retrieval.RagRetrievalService;
import com.example.returnpath.rag.service.RagAuthorizationService;
import com.example.returnpath.rag.service.RagDocumentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * REST endpoints for ReturnPath RAG document ingestion, management, and Q&A.
 */
@RestController
@RequestMapping("/api/rag")
@CrossOrigin(
        origins = "http://localhost:3000",
        allowedHeaders = "*",
        methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.DELETE, RequestMethod.OPTIONS}
)
public class RagController {

    private final RagDocumentService documentService;
    private final RagRetrievalService retrievalService;
    private final RagAuthorizationService authorizationService;

    public RagController(
            RagDocumentService documentService,
            RagRetrievalService retrievalService,
            RagAuthorizationService authorizationService
    ) {
        this.documentService = documentService;
        this.retrievalService = retrievalService;
        this.authorizationService = authorizationService;
    }

    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentUploadResponse> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        User admin = authorizationService.requireAdmin(authorization, userId, userEmail);
        RagDocumentDto saved = documentService.uploadAndIngest(file, admin.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new DocumentUploadResponse("Document uploaded and indexed successfully.", saved));
    }

    @PostMapping("/documents/ingest-folder")
    public ResponseEntity<FolderIngestResponse> ingestKnowledgeBaseFolder(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        User admin = authorizationService.requireAdmin(authorization, userId, userEmail);
        FolderIngestResponse response = documentService.ingestKnowledgeBaseFolder(admin.getEmail());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/documents")
    public ResponseEntity<List<RagDocumentDto>> listDocuments() {
        return ResponseEntity.ok(documentService.listDocuments());
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Map<String, Object>> deleteDocument(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        authorizationService.requireAdmin(authorization, userId, userEmail);
        documentService.deleteDocument(id);
        return ResponseEntity.ok(Map.of(
                "message", "Document deleted successfully.",
                "id", id
        ));
    }

    @PostMapping("/ask")
    public ResponseEntity<RagAskResponse> askQuestion(@RequestBody RagAskRequest request) {
        String question = request != null ? request.getQuestion() : null;
        return ResponseEntity.ok(retrievalService.ask(question));
    }

    @GetMapping("/health")
    public ResponseEntity<RagHealthResponse> health() {
        return ResponseEntity.ok(documentService.getHealth());
    }
}
