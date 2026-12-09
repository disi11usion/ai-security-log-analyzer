SELECT i.source_id, i.category, d.id AS document_id, d.title, d.source, d.license,
       v.id AS version_id, v.version_number, c.id AS chunk_id, c.heading_path, c.content,
       c.source_start, c.source_end, i.id AS index_id, i.publication_revision,
       e.embedding <=> CAST(:embedding AS vector) AS distance
FROM knowledge_publication p
JOIN knowledge_document d ON d.id = p.document_id
JOIN knowledge_index i ON i.id = p.index_id
JOIN knowledge_version v ON v.id = i.version_id
JOIN knowledge_chunk_embedding e ON e.index_id = i.id
JOIN knowledge_chunk c ON c.id = e.chunk_id
WHERE p.space_id = :space AND i.status = 'READY' AND d.status = 'CHUNKED'
  AND (:admin OR d.visibility = 'SHARED') AND (:category = '' OR i.category = :category)
ORDER BY distance, c.id
LIMIT :limit
