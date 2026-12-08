SELECT id, version_number, character_count, content_type, chunk_count, created_at
FROM knowledge_version
WHERE document_id = :documentId AND content_hash = :hash
