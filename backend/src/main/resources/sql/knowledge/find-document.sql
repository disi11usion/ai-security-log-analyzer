SELECT id, title, source, license, visibility, status, created_at, updated_at
FROM knowledge_document
WHERE id = :id AND (:admin OR (visibility = 'SHARED' AND status = 'CHUNKED'))
