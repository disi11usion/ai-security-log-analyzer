SELECT id, version_number, character_count, content_type, chunk_count, created_at, content, content_hash
FROM knowledge_version
WHERE document_id = :documentId AND id = :versionId
