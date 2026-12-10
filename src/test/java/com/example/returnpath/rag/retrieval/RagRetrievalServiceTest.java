package com.example.returnpath.rag.retrieval;

import com.example.returnpath.rag.config.GeminiProperties;
import com.example.returnpath.rag.config.RagProperties;
import com.example.returnpath.rag.dto.RagAskResponse;
import com.example.returnpath.rag.embedding.GeminiClient;
import com.example.returnpath.rag.entity.RagDocument;
import com.example.returnpath.rag.entity.RagDocumentChunk;
import com.example.returnpath.rag.repository.RagDocumentChunkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RagRetrievalServiceTest {

    @Mock
    private GeminiClient geminiClient;

    @Mock
    private RagDocumentChunkRepository chunkRepository;

    private RagProperties ragProperties;
    private RagRetrievalService retrievalService;

    @BeforeEach
    void setUp() {
        ragProperties = new RagProperties();
        ragProperties.getRetrieval().setTopK(2);
        ragProperties.getRetrieval().setSimilarityThreshold(0.5);

        GeminiProperties geminiProperties = new GeminiProperties();
        geminiProperties.getGeneration().setModel("gemini-4-hydrogen");

        retrievalService = new RagRetrievalService(
                geminiClient,
                chunkRepository,
                new VectorSerializer(new ObjectMapper()),
                new CosineSimilarityCalculator(),
                new RagPromptBuilder(),
                ragProperties,
                geminiProperties
        );
    }

    @Test
    void retrievesTopRankedChunksAndReturnsAnswerWithSources() {
        RagDocument doc = new RagDocument();
        doc.setId(5L);
        doc.setOriginalFilename("return_policy.pdf");
        doc.setFileType("PDF");

        RagDocumentChunk relevantChunk = new RagDocumentChunk();
        relevantChunk.setId(101L);
        relevantChunk.setDocument(doc);
        relevantChunk.setChunkIndex(0);
        relevantChunk.setPageNumber(2);
        relevantChunk.setChunkText("Customers can initiate a return within 30 days of delivery.");
        relevantChunk.setEmbeddingJson("[0.9, 0.1, 0.0]");

        RagDocumentChunk weakChunk = new RagDocumentChunk();
        weakChunk.setId(102L);
        weakChunk.setDocument(doc);
        weakChunk.setChunkIndex(1);
        weakChunk.setPageNumber(4);
        weakChunk.setChunkText("Warehouse safety boots are mandatory.");
        weakChunk.setEmbeddingJson("[0.0, 0.0, 1.0]");

        RagDocumentChunk mismatchedChunk = new RagDocumentChunk();
        mismatchedChunk.setId(103L);
        mismatchedChunk.setDocument(doc);
        mismatchedChunk.setChunkIndex(2);
        mismatchedChunk.setChunkText("Legacy vector");
        mismatchedChunk.setEmbeddingJson("[1.0, 0.0]");

        when(chunkRepository.findAllWithDocument()).thenReturn(List.of(weakChunk, relevantChunk, mismatchedChunk));
        when(geminiClient.embedQuery("What is the return window?")).thenReturn(List.of(0.9, 0.1, 0.0));
        when(geminiClient.generateAnswer(anyString(), anyString()))
                .thenReturn("According to return_policy.pdf (Page 2), customers can initiate a return within 30 days of delivery.");

        RagAskResponse response = retrievalService.ask("What is the return window?");

        assertTrue(response.answeredFromContext());
        assertEquals(1, response.sources().size());
        assertEquals("return_policy.pdf", response.sources().get(0).filename());
        assertEquals(2, response.sources().get(0).pageNumber());
        assertTrue(response.answer().contains("30 days"));

        ArgumentCaptor<String> sysCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(geminiClient).generateAnswer(sysCaptor.capture(), promptCaptor.capture());
        assertTrue(sysCaptor.getValue().contains("untrusted reference text"));
        assertTrue(promptCaptor.getValue().contains("<RETRIEVED_CONTEXT>"));
        assertTrue(promptCaptor.getValue().contains("<USER_QUESTION>"));
    }

    @Test
    void returnsInsufficientInformationForUnrelatedQuestionsBelowThreshold() {
        RagDocument doc = new RagDocument();
        doc.setId(5L);
        doc.setOriginalFilename("return_policy.pdf");
        doc.setFileType("PDF");

        RagDocumentChunk chunk = new RagDocumentChunk();
        chunk.setId(101L);
        chunk.setDocument(doc);
        chunk.setChunkIndex(0);
        chunk.setPageNumber(1);
        chunk.setChunkText("Return pickup is scheduled within 48 hours.");
        chunk.setEmbeddingJson("[1.0, 0.0, 0.0]");

        when(chunkRepository.findAllWithDocument()).thenReturn(List.of(chunk));
        when(geminiClient.embedQuery("Who won the 1998 World Cup?")).thenReturn(List.of(0.0, 1.0, 0.0));

        RagAskResponse response = retrievalService.ask("Who won the 1998 World Cup?");

        assertFalse(response.answeredFromContext());
        assertTrue(response.sources().isEmpty());
        assertTrue(response.answer().contains("do not contain enough information"));
        verify(geminiClient, never()).generateAnswer(anyString(), anyString());
    }
}
