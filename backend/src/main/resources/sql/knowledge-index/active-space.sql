SELECT e.*, true AS active FROM knowledge_catalog k JOIN embedding_space e ON e.id = k.active_space_id
WHERE k.singleton
