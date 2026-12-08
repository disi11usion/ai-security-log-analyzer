INSERT INTO knowledge_version (document_id, version_number, content, content_hash, content_type, chunk_count, created_by)
SELECT :documentId, COALESCE(max(version_number), 0) + 1, :content, :hash, :type, :chunkCount, :actor
FROM knowledge_version
WHERE document_id = :documentId
RETURNING id, version_number, character_count, content_type, chunk_count, created_at
