SELECT i.id, i.document_id, i.version_id, i.space_id, i.status, i.attempts, i.failure_code,
       i.updated_at, v.chunk_count,
       (SELECT count(*) FROM knowledge_chunk_embedding e WHERE e.index_id = i.id) AS processed
FROM knowledge_index i JOIN knowledge_version v ON v.id = i.version_id
WHERE i.id = :id
