SELECT e.chunk_id
FROM knowledge_chunk_embedding e
JOIN knowledge_index i ON i.id = e.index_id
JOIN knowledge_document d ON d.id = i.document_id
WHERE i.id = :indexId AND e.chunk_id IN (:chunks)
  AND i.status = 'READY' AND d.status = 'CHUNKED' AND d.visibility = 'SHARED'
