SELECT id, version_number, character_count, content_type, chunk_count, created_at
FROM knowledge_version
WHERE document_id = :documentId
ORDER BY version_number DESC
LIMIT :limit OFFSET :offset
