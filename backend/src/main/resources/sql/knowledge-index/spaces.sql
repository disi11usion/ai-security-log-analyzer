SELECT e.*, e.id = k.active_space_id AS active FROM embedding_space e CROSS JOIN knowledge_catalog k
ORDER BY active DESC, e.id
