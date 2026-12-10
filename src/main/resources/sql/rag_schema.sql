-- Reference MySQL schema for ReturnPath RAG vector and document storage.
-- Hibernate (spring.jpa.hibernate.ddl-auto=update) manages these tables automatically,
-- and this script documents the exact MySQL-compatible table structure.

CREATE TABLE IF NOT EXISTS rag_documents (
    id BIGINT NOT NULL AUTO_INCREMENT,
    original_filename VARCHAR(255) NOT NULL,
    file_type VARCHAR(20) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_path VARCHAR(500) NULL,
    page_count INT NULL,
    chunk_count INT NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'INDEXED',
    uploaded_by VARCHAR(255) NULL,
    uploaded_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_rag_doc_hash (content_hash),
    INDEX idx_rag_doc_filename (original_filename)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rag_document_chunks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id BIGINT NOT NULL,
    chunk_index INT NOT NULL,
    page_number INT NULL,
    chunk_text LONGTEXT NOT NULL,
    embedding_json LONGTEXT NOT NULL,
    embedding_dimension INT NOT NULL,
    embedding_model VARCHAR(100) NOT NULL,
    metadata_json TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_rag_chunk_doc_id (document_id),
    CONSTRAINT fk_rag_chunks_document
        FOREIGN KEY (document_id) REFERENCES rag_documents (id)
        ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
