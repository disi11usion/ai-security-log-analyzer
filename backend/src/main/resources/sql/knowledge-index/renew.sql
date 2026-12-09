UPDATE knowledge_index SET lease_until = now() + interval '60 seconds', updated_at = now()
WHERE id = :id AND status = 'INDEXING' AND lease_id = :lease AND lease_until > now()
