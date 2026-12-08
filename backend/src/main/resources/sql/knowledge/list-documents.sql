SELECT id, title, source, license, visibility, status, created_at, updated_at
FROM knowledge_document
WHERE (:admin OR (visibility = 'SHARED' AND status = 'CHUNKED'))
ORDER BY updated_at DESC, id DESC
LIMIT :limit OFFSET :offset
