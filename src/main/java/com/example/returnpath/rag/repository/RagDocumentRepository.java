package com.example.returnpath.rag.repository;

import com.example.returnpath.rag.entity.RagDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RagDocumentRepository extends JpaRepository<RagDocument, Long> {

    Optional<RagDocument> findByContentHash(String contentHash);

    Optional<RagDocument> findByOriginalFilenameIgnoreCase(String originalFilename);

    Optional<RagDocument> findBySourcePath(String sourcePath);

    List<RagDocument> findAllByOrderByUploadedAtDesc();
}
