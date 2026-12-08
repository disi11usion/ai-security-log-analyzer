SELECT id, chunk_index, content, heading_path, source_start, source_end, character_count, chunking_strategy, strategy_version
FROM knowledge_chunk
WHERE version_id = :versionId
ORDER BY chunk_index
LIMIT :limit OFFSET :offset
