UPDATE knowledge_document
SET updated_at = clock_timestamp(), publication_revision = publication_revision + 1
WHERE id = :id
