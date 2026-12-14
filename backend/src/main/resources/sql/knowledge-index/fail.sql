UPDATE knowledge_index SET
  status = CASE WHEN :retry AND attempts < 3 THEN 'PENDING' ELSE 'FAILED' END,
  available_at = clock_timestamp() + (attempts * interval '1 second'),
  failure_code = :reason, lease_id = NULL, lease_until = NULL, updated_at = clock_timestamp()
WHERE id = (SELECT locked.id FROM knowledge_index locked WHERE locked.id = :id FOR UPDATE)
  AND status = 'INDEXING' AND lease_id = :lease AND lease_until > clock_timestamp()
