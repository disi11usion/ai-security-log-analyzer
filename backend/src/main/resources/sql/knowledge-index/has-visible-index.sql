SELECT EXISTS (
    SELECT 1 FROM knowledge_publication p
    JOIN knowledge_index i ON i.id = p.index_id
    JOIN knowledge_document d ON d.id = p.document_id
    WHERE p.space_id = :space AND i.status = 'READY' AND d.status = 'CHUNKED'
      AND (:admin OR d.visibility = 'SHARED')
)
