package com.example.returnpath.rag.service;

import com.example.returnpath.rag.config.GeminiProperties;
import com.example.returnpath.rag.config.RagProperties;
import com.example.returnpath.rag.document.DocumentTextExtractor;
import com.example.returnpath.rag.document.ExtractedDocument;
import com.example.returnpath.rag.document.TextChunk;
import com.example.returnpath.rag.document.TextChunker;
import com.example.returnpath.rag.dto.FolderIngestItemResult;
import com.example.returnpath.rag.dto.FolderIngestResponse;
import com.example.returnpath.rag.dto.RagDocumentDto;
import com.example.returnpath.rag.dto.RagHealthResponse;
import com.example.returnpath.rag.embedding.GeminiApiException;
import com.example.returnpath.rag.embedding.GeminiClient;
import com.example.returnpath.rag.entity.RagDocument;
import com.example.returnpath.rag.entity.RagDocumentChunk;
import com.example.returnpath.rag.repository.RagDocumentChunkRepository;
import com.example.returnpath.rag.repository.RagDocumentRepository;
import com.example.returnpath.rag.retrieval.VectorSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Handles validation, extraction, chunking, embedding generation, and MySQL persistence
 * for uploaded documents and batch knowledge-base folder ingestion.
 */
@Service
public class RagDocumentService {

    private static final Logger log = LoggerFactory.getLogger(RagDocumentService.class);

    private final DocumentTextExtractor textExtractor;
    private final TextChunker textChunker;
    private final GeminiClient geminiClient;
    private final VectorSerializer vectorSerializer;
    private final RagDocumentRepository documentRepository;
    private final RagDocumentChunkRepository chunkRepository;
    private final GeminiProperties geminiProperties;
    private final RagProperties ragProperties;
    private final ObjectMapper objectMapper;

    public RagDocumentService(
            DocumentTextExtractor textExtractor,
            TextChunker textChunker,
            GeminiClient geminiClient,
            VectorSerializer vectorSerializer,
            RagDocumentRepository documentRepository,
            RagDocumentChunkRepository chunkRepository,
            GeminiProperties geminiProperties,
            RagProperties ragProperties,
            ObjectMapper objectMapper
    ) {
        this.textExtractor = textExtractor;
        this.textChunker = textChunker;
        this.geminiClient = geminiClient;
        this.vectorSerializer = vectorSerializer;
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.geminiProperties = geminiProperties;
        this.ragProperties = ragProperties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public RagDocumentDto uploadAndIngest(MultipartFile file, String adminEmail) {
        if (file == null || file.isEmpty()) {
            throw new RagBadRequestException("Please select a non-empty PDF, DOCX, or TXT file to upload.");
        }

        long maxBytes = ragProperties.getUpload().getMaxFileSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new RagBadRequestException(
                    "File exceeds maximum allowed size of " + (maxBytes / (1024 * 1024)) + " MB."
            );
        }

        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.isBlank()) {
            throw new RagBadRequestException("Uploaded file must have a valid filename.");
        }
        String sanitizedFilename = Paths.get(rawName).getFileName().toString();

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new RagBadRequestException("Failed to read uploaded file: " + ex.getMessage());
        }

        String contentHash = sha256Hex(bytes);
        Optional<RagDocument> duplicateByHash = documentRepository.findByContentHash(contentHash);
        if (duplicateByHash.isPresent()) {
            throw new RagDuplicateDocumentException(
                    "Document '" + duplicateByHash.get().getOriginalFilename()
                            + "' with identical content is already indexed."
            );
        }

        ExtractedDocument extracted = extractValidatedDocument(sanitizedFilename, bytes);
        List<TextChunk> textChunks = textChunker.chunk(extracted);
        if (textChunks.isEmpty()) {
            throw new RagBadRequestException("No text chunks could be generated from '" + sanitizedFilename + "'.");
        }

        // Generate all embeddings before mutating database state
        List<RagDocumentChunk> chunkEntities = buildChunkEntities(extracted, textChunks, "UPLOAD");

        RagDocument document = documentRepository.findByOriginalFilenameIgnoreCase(sanitizedFilename)
                .orElseGet(RagDocument::new);

        document.setOriginalFilename(sanitizedFilename);
        document.setFileType(extracted.fileType());
        document.setFileSizeBytes((long) bytes.length);
        document.setContentHash(contentHash);
        document.setSourceType("UPLOAD");
        document.setSourcePath(null);
        document.setPageCount(extracted.pageCount());
        document.setStatus("INDEXED");
        document.setUploadedBy(adminEmail);
        document.replaceChunks(chunkEntities);

        RagDocument saved = documentRepository.save(document);
        log.info("Indexed uploaded document id={} filename='{}' chunks={}",
                saved.getId(), saved.getOriginalFilename(), saved.getChunkCount());
        return toDto(saved);
    }

    public FolderIngestResponse ingestKnowledgeBaseFolder(String adminEmail) {
        Path kbDir = Paths.get(ragProperties.getKnowledgeBase().getDir()).toAbsolutePath().normalize();
        if (!Files.exists(kbDir)) {
            try {
                Files.createDirectories(kbDir);
            } catch (IOException ex) {
                throw new RagBadRequestException("Unable to access knowledge-base directory: " + ex.getMessage());
            }
        }
        if (!Files.isDirectory(kbDir)) {
            throw new RagBadRequestException("Configured knowledge-base path is not a directory: " + kbDir);
        }

        List<Path> supportedFiles;
        try (Stream<Path> walk = Files.walk(kbDir)) {
            supportedFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(path -> textExtractor.isSupportedFilename(path.getFileName().toString()))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        } catch (IOException ex) {
            throw new RagBadRequestException("Failed to scan knowledge-base directory: " + ex.getMessage());
        }

        int processed = 0;
        int skipped = 0;
        int failed = 0;
        List<FolderIngestItemResult> items = new ArrayList<>();

        for (Path filePath : supportedFiles) {
            String relativePath = kbDir.relativize(filePath).toString().replace('\\', '/');
            String filename = filePath.getFileName().toString();

            try {
                byte[] bytes = Files.readAllBytes(filePath);
                if (bytes.length == 0) {
                    failed++;
                    items.add(new FolderIngestItemResult(relativePath, "FAILED", "File is empty.", 0));
                    continue;
                }

                String contentHash = sha256Hex(bytes);
                Optional<RagDocument> existingByPath = documentRepository.findBySourcePath(relativePath);
                Optional<RagDocument> existingByHash = documentRepository.findByContentHash(contentHash);

                if (existingByPath.isPresent() && contentHash.equals(existingByPath.get().getContentHash())) {
                    skipped++;
                    items.add(new FolderIngestItemResult(
                            relativePath,
                            "SKIPPED",
                            "Document unchanged; already indexed.",
                            existingByPath.get().getChunkCount()
                    ));
                    continue;
                }

                if (existingByPath.isEmpty() && existingByHash.isPresent()) {
                    skipped++;
                    items.add(new FolderIngestItemResult(
                            relativePath,
                            "SKIPPED",
                            "Identical content already indexed as '" + existingByHash.get().getOriginalFilename() + "'.",
                            existingByHash.get().getChunkCount()
                    ));
                    continue;
                }

                ExtractedDocument extracted = extractValidatedDocument(filename, bytes);
                List<TextChunk> textChunks = textChunker.chunk(extracted);
                if (textChunks.isEmpty()) {
                    failed++;
                    items.add(new FolderIngestItemResult(relativePath, "FAILED", "No chunks produced.", 0));
                    continue;
                }

                List<RagDocumentChunk> chunkEntities = buildChunkEntities(extracted, textChunks, "KNOWLEDGE_BASE");

                RagDocument document = existingByPath.orElseGet(RagDocument::new);
                document.setOriginalFilename(filename);
                document.setFileType(extracted.fileType());
                document.setFileSizeBytes((long) bytes.length);
                document.setContentHash(contentHash);
                document.setSourceType("KNOWLEDGE_BASE");
                document.setSourcePath(relativePath);
                document.setPageCount(extracted.pageCount());
                document.setStatus("INDEXED");
                document.setUploadedBy(adminEmail);
                document.replaceChunks(chunkEntities);

                RagDocument saved = documentRepository.save(document);
                processed++;
                items.add(new FolderIngestItemResult(
                        relativePath,
                        "INDEXED",
                        "Successfully indexed " + saved.getChunkCount() + " chunks.",
                        saved.getChunkCount()
                ));
            } catch (GeminiApiException ex) {
                // Fail fast on API key or quota errors instead of repeating failing calls
                if ("GEMINI_API_KEY_MISSING".equals(ex.getErrorCode())
                        || "GEMINI_INVALID_API_KEY".equals(ex.getErrorCode())
                        || "GEMINI_QUOTA_EXCEEDED".equals(ex.getErrorCode())) {
                    throw ex;
                }
                failed++;
                items.add(new FolderIngestItemResult(relativePath, "FAILED", ex.getMessage(), 0));
            } catch (Exception ex) {
                failed++;
                items.add(new FolderIngestItemResult(relativePath, "FAILED", ex.getMessage(), 0));
            }
        }

        return new FolderIngestResponse(
                ragProperties.getKnowledgeBase().getDir(),
                processed,
                skipped,
                failed,
                items
        );
    }

    @Transactional(readOnly = true)
    public List<RagDocumentDto> listDocuments() {
        return documentRepository.findAllByOrderByUploadedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public void deleteDocument(Long id) {
        RagDocument document = documentRepository.findById(id)
                .orElseThrow(() -> new RagNotFoundException("Document not found with ID: " + id));
        documentRepository.delete(document);
    }

    @Transactional(readOnly = true)
    public RagHealthResponse getHealth() {
        return new RagHealthResponse(
                "UP",
                geminiClient.isApiKeyConfigured(),
                geminiProperties.getEmbedding().getModel(),
                geminiProperties.getGeneration().getModel(),
                documentRepository.count(),
                chunkRepository.count(),
                ragProperties.getKnowledgeBase().getDir()
        );
    }

    private ExtractedDocument extractValidatedDocument(String filename, byte[] bytes) {
        try {
            return textExtractor.extract(filename, bytes);
        } catch (RagBadRequestException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new RagBadRequestException("Failed to extract text from '" + filename + "': " + ex.getMessage());
        }
    }

    private List<RagDocumentChunk> buildChunkEntities(
            ExtractedDocument extracted,
            List<TextChunk> textChunks,
            String sourceType
    ) {
        String embeddingModel = geminiProperties.getEmbedding().getModel();
        List<RagDocumentChunk> entities = new ArrayList<>(textChunks.size());

        for (TextChunk chunk : textChunks) {
            List<Double> vector = geminiClient.embedDocument(extracted.filename(), chunk.text());
            if (vector == null || vector.isEmpty()) {
                throw new IllegalStateException("Received empty embedding vector from Gemini.");
            }

            RagDocumentChunk entity = new RagDocumentChunk();
            entity.setChunkIndex(chunk.chunkIndex());
            entity.setPageNumber(chunk.pageNumber());
            entity.setChunkText(chunk.text());
            entity.setEmbeddingJson(vectorSerializer.toJson(vector));
            entity.setEmbeddingDimension(vector.size());
            entity.setEmbeddingModel(embeddingModel);
            entity.setMetadataJson(buildMetadataJson(extracted, chunk, sourceType));
            entities.add(entity);
        }

        return entities;
    }

    private String buildMetadataJson(ExtractedDocument extracted, TextChunk chunk, String sourceType) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("filename", extracted.filename());
        metadata.put("fileType", extracted.fileType());
        metadata.put("sourceType", sourceType);
        metadata.put("chunkIndex", chunk.chunkIndex());
        if (chunk.pageNumber() != null) {
            metadata.put("pageNumber", chunk.pageNumber());
        }
        return objectMapper.writeValueAsString(metadata);
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable.", ex);
        }
    }

    private RagDocumentDto toDto(RagDocument doc) {
        return new RagDocumentDto(
                doc.getId(),
                doc.getOriginalFilename(),
                doc.getFileType(),
                doc.getFileSizeBytes(),
                doc.getSourceType(),
                doc.getPageCount(),
                doc.getChunkCount(),
                doc.getStatus(),
                doc.getUploadedBy(),
                doc.getUploadedAt(),
                doc.getUpdatedAt()
        );
    }
}
