INSERT INTO knowledge_publication (document_id, space_id, index_id)
VALUES (:document, :space, :id)
ON CONFLICT (space_id, document_id) DO UPDATE SET index_id = EXCLUDED.index_id
