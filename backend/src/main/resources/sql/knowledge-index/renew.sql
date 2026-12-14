UPDATE knowledge_index SET lease_until = clock_timestamp() + interval '60 seconds', updated_at = clock_timestamp()
WHERE id = (SELECT locked.id FROM knowledge_index locked WHERE locked.id = :id FOR UPDATE)
  AND status = 'INDEXING' AND lease_id = :lease AND lease_until > clock_timestamp()
