SELECT EXISTS (SELECT 1 FROM knowledge_version WHERE document_id = :documentId AND id = :versionId)
