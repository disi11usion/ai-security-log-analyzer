WITH candidate AS (
    SELECT id FROM knowledge_index
    WHERE attempts < 3 AND ((status = 'PENDING' AND available_at <= now())
                         OR (status = 'INDEXING' AND lease_until <= now()))
    ORDER BY available_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
)
UPDATE knowledge_index i SET status = 'INDEXING', lease_id = gen_random_uuid(),
    lease_until = now() + interval '60 seconds', attempts = i.attempts + 1, updated_at = now()
FROM candidate, embedding_space space
WHERE i.id = candidate.id AND space.id = i.space_id
RETURNING i.id, i.document_id, i.version_id, i.space_id, i.publication_revision, i.lease_id, i.dimensions,
          space.provider, space.model, space.model_revision, space.preprocessor, i.attempts,
          extract(epoch FROM clock_timestamp()-i.available_at)*1000 AS wait_ms
