UPDATE knowledge_index SET
  status = CASE WHEN :retry AND attempts < 3 THEN 'PENDING' ELSE 'FAILED' END,
  available_at = now() + (attempts * interval '1 second'),
  failure_code = :reason, lease_id = NULL, lease_until = NULL, updated_at = now()
WHERE id = :id AND status = 'INDEXING' AND lease_id = :lease AND lease_until > now()
