UPDATE knowledge_index SET status = 'FAILED', failure_code = 'LEASE_EXPIRED',
  lease_id = NULL, lease_until = NULL, updated_at = now()
WHERE status = 'INDEXING' AND attempts >= 3 AND lease_until <= now()
