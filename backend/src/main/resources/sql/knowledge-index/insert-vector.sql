INSERT INTO knowledge_chunk_embedding (index_id, version_id, dimensions, chunk_id, input_hash, embedding)
VALUES (:id, :version, :dimensions, :chunk, :hash, CAST(:embedding AS vector))
ON CONFLICT (index_id, chunk_id) DO NOTHING
