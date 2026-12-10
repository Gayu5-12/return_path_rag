package com.example.returnpath.rag.repository;

import com.example.returnpath.rag.entity.RagDocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RagDocumentChunkRepository extends JpaRepository<RagDocumentChunk, Long> {

    @Query("SELECT c FROM RagDocumentChunk c JOIN FETCH c.document")
    List<RagDocumentChunk> findAllWithDocument();

    long countByDocumentId(Long documentId);
}
