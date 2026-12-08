INSERT INTO knowledge_chunk (version_id, chunk_index, content, heading_path, source_start, source_end,
                             character_count, chunking_strategy, strategy_version)
VALUES (:versionId, :index, :content, :headingPath, :start, :end, :count, :strategy, :strategyVersion)
