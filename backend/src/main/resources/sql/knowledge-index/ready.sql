UPDATE knowledge_index i SET status = 'READY', failure_code = NULL, lease_id = NULL,
  lease_until = NULL, updated_at = now()
WHERE i.id = :id AND i.status = 'INDEXING' AND i.lease_id = :lease AND i.lease_until > now()
  AND (SELECT count(*) FROM knowledge_chunk_embedding c WHERE c.index_id = i.id)
      = (SELECT chunk_count FROM knowledge_version v WHERE v.id = i.version_id)
