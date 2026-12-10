package com.example.returnpath.rag.retrieval;

import com.example.returnpath.rag.config.GeminiProperties;
import com.example.returnpath.rag.config.RagProperties;
import com.example.returnpath.rag.dto.RagAskResponse;
import com.example.returnpath.rag.dto.SourceCitationDto;
import com.example.returnpath.rag.embedding.GeminiClient;
import com.example.returnpath.rag.entity.RagDocumentChunk;
import com.example.returnpath.rag.repository.RagDocumentChunkRepository;
import com.example.returnpath.rag.service.RagBadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Executes semantic retrieval over MySQL-stored embeddings and generates grounded Gemini answers.
 */
@Service
public class RagRetrievalService {

    private static final Logger log = LoggerFactory.getLogger(RagRetrievalService.class);
    private static final int EXCERPT_PREVIEW_LENGTH = 220;

    private final GeminiClient geminiClient;
    private final RagDocumentChunkRepository chunkRepository;
    private final VectorSerializer vectorSerializer;
    private final CosineSimilarityCalculator similarityCalculator;
    private final RagPromptBuilder promptBuilder;
    private final RagProperties ragProperties;
    private final GeminiProperties geminiProperties;

    public RagRetrievalService(
            GeminiClient geminiClient,
            RagDocumentChunkRepository chunkRepository,
            VectorSerializer vectorSerializer,
            CosineSimilarityCalculator similarityCalculator,
            RagPromptBuilder promptBuilder,
            RagProperties ragProperties,
            GeminiProperties geminiProperties
    ) {
        this.geminiClient = geminiClient;
        this.chunkRepository = chunkRepository;
        this.vectorSerializer = vectorSerializer;
        this.similarityCalculator = similarityCalculator;
        this.promptBuilder = promptBuilder;
        this.ragProperties = ragProperties;
        this.geminiProperties = geminiProperties;
    }

    @Transactional(readOnly = true)
    public RagAskResponse ask(String rawQuestion) {
        if (rawQuestion == null || rawQuestion.isBlank()) {
            throw new RagBadRequestException("Question must not be empty.");
        }
        String question = rawQuestion.trim();

        List<RagDocumentChunk> allChunks = chunkRepository.findAllWithDocument();
        if (allChunks.isEmpty()) {
            return new RagAskResponse(
                    question,
                    "No knowledge-base documents are currently indexed. Please ask an administrator to upload ReturnPath policy documents first.",
                    false,
                    geminiProperties.getGeneration().getModel(),
                    List.of()
            );
        }

        List<Double> queryEmbeddingList = geminiClient.embedQuery(question);
        double[] queryVector = toPrimitiveArray(queryEmbeddingList);
        if (queryVector.length == 0) {
            throw new IllegalStateException("Gemini returned an empty query embedding vector.");
        }

        double threshold = ragProperties.getRetrieval().getSimilarityThreshold();
        int topK = Math.max(1, ragProperties.getRetrieval().getTopK());

        List<ScoredChunk> matchingChunks = new ArrayList<>();
        for (RagDocumentChunk chunk : allChunks) {
            double[] chunkVector = vectorSerializer.fromJson(chunk.getEmbeddingJson());
            if (chunkVector.length == 0) {
                log.warn("Skipping chunk id={} due to invalid or empty embedding vector.", chunk.getId());
                continue;
            }
            if (chunkVector.length != queryVector.length) {
                log.warn("Skipping chunk id={} due to embedding dimension mismatch (chunk={}, query={}).",
                        chunk.getId(), chunkVector.length, queryVector.length);
                continue;
            }

            double score = similarityCalculator.cosineSimilarity(queryVector, chunkVector);
            if (score >= threshold) {
                matchingChunks.add(new ScoredChunk(chunk, score));
            }
        }

        matchingChunks.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
        List<ScoredChunk> topChunks = matchingChunks.size() > topK
                ? matchingChunks.subList(0, topK)
                : matchingChunks;

        if (topChunks.isEmpty()) {
            return new RagAskResponse(
                    question,
                    RagPromptBuilder.INSUFFICIENT_INFO_MESSAGE,
                    false,
                    geminiProperties.getGeneration().getModel(),
                    List.of()
            );
        }

        String systemInstruction = promptBuilder.buildSystemInstruction();
        String userPrompt = promptBuilder.buildUserPrompt(question, topChunks);
        String answer = geminiClient.generateAnswer(systemInstruction, userPrompt);

        List<SourceCitationDto> citations = topChunks.stream()
                .map(this::toCitation)
                .toList();

        return new RagAskResponse(
                question,
                answer,
                true,
                geminiProperties.getGeneration().getModel(),
                citations
        );
    }

    private SourceCitationDto toCitation(ScoredChunk scored) {
        RagDocumentChunk chunk = scored.chunk();
        return new SourceCitationDto(
                chunk.getDocument().getId(),
                chunk.getDocument().getOriginalFilename(),
                chunk.getDocument().getFileType(),
                chunk.getPageNumber(),
                chunk.getChunkIndex(),
                Math.round(scored.score() * 10000.0) / 10000.0,
                buildExcerpt(chunk.getChunkText())
        );
    }

    private String buildExcerpt(String text) {
        if (text == null) {
            return "";
        }
        String singleLine = text.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= EXCERPT_PREVIEW_LENGTH) {
            return singleLine;
        }
        return singleLine.substring(0, EXCERPT_PREVIEW_LENGTH - 3) + "...";
    }

    private double[] toPrimitiveArray(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return new double[0];
        }
        double[] array = new double[values.size()];
        for (int i = 0; i < values.size(); i++) {
            Double val = values.get(i);
            if (val == null || !Double.isFinite(val)) {
                return new double[0];
            }
            array[i] = val;
        }
        return array;
    }
}
