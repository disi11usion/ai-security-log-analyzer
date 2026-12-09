SELECT d.publication_revision, v.content_hash
FROM knowledge_document d JOIN knowledge_version v ON v.document_id = d.id
WHERE d.id = :document AND d.status = 'CHUNKED' AND v.id = :version
  AND v.version_number = (SELECT max(version_number) FROM knowledge_version WHERE document_id = d.id)
FOR UPDATE OF d
