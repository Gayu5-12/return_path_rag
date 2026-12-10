package com.example.returnpath.rag.controller;

import com.example.returnpath.entity.User;
import com.example.returnpath.rag.dto.RagAskResponse;
import com.example.returnpath.rag.dto.RagDocumentDto;
import com.example.returnpath.rag.dto.RagHealthResponse;
import com.example.returnpath.rag.dto.SourceCitationDto;
import com.example.returnpath.rag.embedding.GeminiApiException;
import com.example.returnpath.rag.retrieval.RagRetrievalService;
import com.example.returnpath.rag.service.RagAuthorizationService;
import com.example.returnpath.rag.service.RagBadRequestException;
import com.example.returnpath.rag.service.RagDocumentService;
import com.example.returnpath.rag.service.RagDuplicateDocumentException;
import com.example.returnpath.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RagController.class)
@Import({RagAuthorizationService.class, RagExceptionHandler.class})
class RagControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RagDocumentService documentService;

    @MockitoBean
    private RagRetrievalService retrievalService;

    @MockitoBean
    private UserRepository userRepository;

    private User adminUser;
    private User customerUser;

    @BeforeEach
    void setUp() {
        adminUser = new User();
        adminUser.setId(3L);
        adminUser.setName("Admin");
        adminUser.setEmail("admin@returnpath.com");
        adminUser.setRole("ADMIN");

        customerUser = new User();
        customerUser.setId(1L);
        customerUser.setName("Customer");
        customerUser.setEmail("customer@gmail.com");
        customerUser.setRole("USER");
    }

    @Test
    void uploadDocumentSucceedsForAdmin() throws Exception {
        when(userRepository.findById(3L)).thenReturn(Optional.of(adminUser));
        RagDocumentDto dto = new RagDocumentDto(
                10L, "policy.pdf", "PDF", 1200L, "UPLOAD",
                2, 3, "INDEXED", "admin@returnpath.com", LocalDateTime.now(), LocalDateTime.now()
        );
        when(documentService.uploadAndIngest(any(), eq("admin@returnpath.com"))).thenReturn(dto);

        MockMultipartFile file = new MockMultipartFile("file", "policy.pdf", "application/pdf", "pdf".getBytes());

        mockMvc.perform(multipart("/api/rag/documents/upload")
                        .file(file)
                        .header("X-User-Id", "3")
                        .header("X-User-Email", "admin@returnpath.com"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.originalFilename").value("policy.pdf"))
                .andExpect(jsonPath("$.document.chunkCount").value(3));
    }

    @Test
    void uploadAndDeleteRejectUnauthorizedAndNonAdminUsers() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "policy.pdf", "application/pdf", "pdf".getBytes());

        // Missing credentials -> 401
        mockMvc.perform(multipart("/api/rag/documents/upload").file(file))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/rag/documents/1"))
                .andExpect(status().isUnauthorized());

        // Non-admin USER -> 403
        when(userRepository.findById(1L)).thenReturn(Optional.of(customerUser));
        mockMvc.perform(multipart("/api/rag/documents/upload")
                        .file(file)
                        .header("X-User-Id", "1")
                        .header("X-User-Email", "customer@gmail.com"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/rag/documents/1")
                        .header("X-User-Id", "1")
                        .header("X-User-Email", "customer@gmail.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadHandlesBadRequestAndDuplicateConflict() throws Exception {
        when(userRepository.findById(3L)).thenReturn(Optional.of(adminUser));
        MockMultipartFile file = new MockMultipartFile("file", "bad.exe", "application/octet-stream", "x".getBytes());

        when(documentService.uploadAndIngest(any(), eq("admin@returnpath.com")))
                .thenThrow(new RagBadRequestException("Unsupported file type"));

        mockMvc.perform(multipart("/api/rag/documents/upload")
                        .file(file)
                        .header("X-User-Id", "3")
                        .header("X-User-Email", "admin@returnpath.com"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        when(documentService.uploadAndIngest(any(), eq("admin@returnpath.com")))
                .thenThrow(new RagDuplicateDocumentException("Duplicate document"));

        mockMvc.perform(multipart("/api/rag/documents/upload")
                        .file(file)
                        .header("X-User-Id", "3")
                        .header("X-User-Email", "admin@returnpath.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DUPLICATE_DOCUMENT"));
    }

    @Test
    void askReturnsAnswerWithSourcesAndPropagatesGeminiErrorsSafely() throws Exception {
        RagAskResponse response = new RagAskResponse(
                "What is the return policy?",
                "Returns are accepted within 30 days.",
                true,
                "gemini-4-hydrogen",
                List.of(new SourceCitationDto(1L, "return_policy.pdf", "PDF", 1, 0, 0.91, "30-day policy..."))
        );
        when(retrievalService.ask("What is the return policy?")).thenReturn(response);

        mockMvc.perform(post("/api/rag/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the return policy?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredFromContext").value(true))
                .andExpect(jsonPath("$.sources[0].filename").value("return_policy.pdf"))
                .andExpect(jsonPath("$.sources[0].pageNumber").value(1));

        when(retrievalService.ask("Trigger error"))
                .thenThrow(new GeminiApiException(HttpStatus.TOO_MANY_REQUESTS, "GEMINI_QUOTA_EXCEEDED", "Quota exceeded"));

        mockMvc.perform(post("/api/rag/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Trigger error\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("GEMINI_QUOTA_EXCEEDED"));
    }

    @Test
    void deleteAndHealthEndpointsWork() throws Exception {
        when(userRepository.findById(3L)).thenReturn(Optional.of(adminUser));
        doNothing().when(documentService).deleteDocument(10L);

        mockMvc.perform(delete("/api/rag/documents/10")
                        .header("X-User-Id", "3")
                        .header("X-User-Email", "admin@returnpath.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));

        when(documentService.getHealth()).thenReturn(
                new RagHealthResponse("UP", true, "gemini-embedding-2", "gemini-4-hydrogen", 2, 10, "knowledge-base")
        );
        mockMvc.perform(get("/api/rag/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.apiKeyConfigured").value(true));
    }
}
