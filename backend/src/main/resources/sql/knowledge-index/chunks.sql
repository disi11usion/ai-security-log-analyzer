SELECT c.id, c.content FROM knowledge_chunk c
WHERE c.version_id = :version
  AND NOT EXISTS (SELECT 1 FROM knowledge_chunk_embedding e WHERE e.index_id = :id AND e.chunk_id = c.id)
ORDER BY c.chunk_index LIMIT :limit
