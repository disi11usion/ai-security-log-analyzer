INSERT INTO knowledge_index (document_id, version_id, space_id, dimensions, publication_revision,
                             source_id, category, created_by)
VALUES (:document, :version, :space, :dimensions, :revision, :source, :category, :actor)
ON CONFLICT (document_id, version_id, space_id, publication_revision)
DO UPDATE SET
    status = CASE WHEN knowledge_index.status = 'FAILED' THEN 'PENDING' ELSE knowledge_index.status END,
    attempts = CASE WHEN knowledge_index.status = 'FAILED' THEN 0 ELSE knowledge_index.attempts END,
    available_at = CASE WHEN knowledge_index.status = 'FAILED' THEN now() ELSE knowledge_index.available_at END,
    failure_code = CASE WHEN knowledge_index.status = 'FAILED' THEN NULL ELSE knowledge_index.failure_code END,
    updated_at = CASE WHEN knowledge_index.status = 'FAILED' THEN now() ELSE knowledge_index.updated_at END
RETURNING id
