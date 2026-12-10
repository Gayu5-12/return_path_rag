package com.example.returnpath.rag.service;

import com.example.returnpath.rag.config.GeminiProperties;
import com.example.returnpath.rag.config.RagProperties;
import com.example.returnpath.rag.document.DocumentTextExtractor;
import com.example.returnpath.rag.document.TextChunker;
import com.example.returnpath.rag.dto.FolderIngestResponse;
import com.example.returnpath.rag.dto.RagDocumentDto;
import com.example.returnpath.rag.embedding.GeminiClient;
import com.example.returnpath.rag.entity.RagDocument;
import com.example.returnpath.rag.repository.RagDocumentChunkRepository;
import com.example.returnpath.rag.repository.RagDocumentRepository;
import com.example.returnpath.rag.retrieval.VectorSerializer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RagDocumentServiceTest {

    @Mock
    private GeminiClient geminiClient;

    @Mock
    private RagDocumentRepository documentRepository;

    @Mock
    private RagDocumentChunkRepository chunkRepository;

    private RagProperties ragProperties;
    private RagDocumentService service;

    @BeforeEach
    void setUp() {
        GeminiProperties geminiProperties = new GeminiProperties();
        geminiProperties.getEmbedding().setModel("gemini-embedding-2");

        ragProperties = new RagProperties();
        ragProperties.getChunking().setChunkSize(500);
        ragProperties.getChunking().setChunkOverlap(100);

        ObjectMapper objectMapper = new ObjectMapper();
        service = new RagDocumentService(
                new DocumentTextExtractor(),
                new TextChunker(ragProperties),
                geminiClient,
                new VectorSerializer(objectMapper),
                documentRepository,
                chunkRepository,
                geminiProperties,
                ragProperties,
                objectMapper
        );
    }

    @Test
    void uploadsPdfExtractsChunksAndPersistsEmbeddings() throws IOException {
        byte[] pdfBytes = createSamplePdf("ReturnPath 30-day return policy applies to unopened items.");
        MockMultipartFile file = new MockMultipartFile(
                "file", "return_policy.pdf", "application/pdf", pdfBytes
        );

        when(documentRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(documentRepository.findByOriginalFilenameIgnoreCase("return_policy.pdf")).thenReturn(Optional.empty());
        when(geminiClient.embedDocument(eq("return_policy.pdf"), anyString()))
                .thenReturn(List.of(0.5, 0.5, 0.7));
        when(documentRepository.save(any(RagDocument.class))).thenAnswer(inv -> {
            RagDocument doc = inv.getArgument(0);
            doc.setId(1L);
            return doc;
        });

        RagDocumentDto dto = service.uploadAndIngest(file, "admin@returnpath.com");

        assertEquals(1L, dto.id());
        assertEquals("return_policy.pdf", dto.originalFilename());
        assertEquals("PDF", dto.fileType());
        assertEquals(1, dto.pageCount());
        assertEquals(1, dto.chunkCount());
        assertEquals("INDEXED", dto.status());
        verify(geminiClient, times(1)).embedDocument(eq("return_policy.pdf"), contains("30-day return policy"));
        verify(documentRepository).save(argThat(doc ->
                doc.getChunks().size() == 1
                        && Integer.valueOf(1).equals(doc.getChunks().get(0).getPageNumber())
                        && doc.getChunks().get(0).getEmbeddingDimension() == 3
        ));
    }

    @Test
    void rejectsDuplicateDocumentUpload() {
        byte[] bytes = "Duplicate policy text".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "policy.txt", "text/plain", bytes);

        RagDocument existing = new RagDocument();
        existing.setId(7L);
        existing.setOriginalFilename("policy.txt");
        when(documentRepository.findByContentHash(anyString())).thenReturn(Optional.of(existing));

        assertThrows(RagDuplicateDocumentException.class,
                () -> service.uploadAndIngest(file, "admin@returnpath.com"));
        verifyNoInteractions(geminiClient);
    }

    @Test
    void rejectsEmptyAndUnsupportedUploads() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        assertThrows(RagBadRequestException.class, () -> service.uploadAndIngest(empty, "admin@returnpath.com"));

        MockMultipartFile exe = new MockMultipartFile("file", "script.sh", "text/plain", "echo hi".getBytes());
        when(documentRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        assertThrows(RagBadRequestException.class, () -> service.uploadAndIngest(exe, "admin@returnpath.com"));
    }

    @Test
    void batchIngestsFolderAndSkipsUnchangedFiles(@TempDir Path tempDir) throws Exception {
        ragProperties.getKnowledgeBase().setDir(tempDir.toString());

        Path unchangedFile = tempDir.resolve("unchanged.txt");
        byte[] unchangedBytes = "Same policy text".getBytes(StandardCharsets.UTF_8);
        Files.write(unchangedFile, unchangedBytes);

        Path newFile = tempDir.resolve("new_guide.txt");
        Files.writeString(newFile, "New return inspection guide.");

        RagDocument alreadyIndexed = new RagDocument();
        alreadyIndexed.setId(10L);
        alreadyIndexed.setOriginalFilename("unchanged.txt");
        alreadyIndexed.setContentHash(sha256(unchangedBytes));
        alreadyIndexed.setChunkCount(1);

        when(documentRepository.findBySourcePath("unchanged.txt")).thenReturn(Optional.of(alreadyIndexed));
        when(documentRepository.findBySourcePath("new_guide.txt")).thenReturn(Optional.empty());
        when(documentRepository.findByContentHash(anyString())).thenReturn(Optional.empty());
        when(geminiClient.embedDocument(eq("new_guide.txt"), anyString())).thenReturn(List.of(0.1, 0.9));
        when(documentRepository.save(any(RagDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        FolderIngestResponse response = service.ingestKnowledgeBaseFolder("admin@returnpath.com");

        assertEquals(1, response.processedCount());
        assertEquals(1, response.skippedCount());
        assertEquals(0, response.failedCount());
        verify(geminiClient, times(1)).embedDocument(eq("new_guide.txt"), anyString());
    }

    private byte[] createSamplePdf(String text) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
