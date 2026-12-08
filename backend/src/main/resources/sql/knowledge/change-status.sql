UPDATE knowledge_document
SET status = :status, updated_at = clock_timestamp(), publication_revision = publication_revision + 1
WHERE id = :id AND status <> :status
