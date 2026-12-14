UPDATE knowledge_index i SET status = 'READY', failure_code = NULL, lease_id = NULL,
  lease_until = NULL, updated_at = clock_timestamp()
WHERE i.id = (SELECT locked.id FROM knowledge_index locked WHERE locked.id = :id FOR UPDATE)
  AND i.status = 'INDEXING' AND i.lease_id = :lease AND i.lease_until > clock_timestamp()
  AND (SELECT count(*) FROM knowledge_chunk_embedding c WHERE c.index_id = i.id)
      = (SELECT chunk_count FROM knowledge_version v WHERE v.id = i.version_id)
