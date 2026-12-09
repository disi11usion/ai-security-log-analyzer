UPDATE knowledge_catalog k SET active_space_id = :space
WHERE singleton AND EXISTS (SELECT 1 FROM embedding_space WHERE id = :space)
  AND EXISTS (SELECT 1 FROM knowledge_publication p JOIN knowledge_document d ON d.id = p.document_id
              WHERE p.space_id = :space AND d.status = 'CHUNKED')
  AND NOT EXISTS (
    SELECT 1 FROM knowledge_publication old JOIN knowledge_document d ON d.id = old.document_id
    WHERE old.space_id = k.active_space_id AND d.status = 'CHUNKED'
      AND NOT EXISTS (
        SELECT 1 FROM knowledge_publication next
        JOIN knowledge_index new_index ON new_index.id = next.index_id
        JOIN knowledge_index old_index ON old_index.id = old.index_id
        WHERE next.space_id = :space AND next.document_id = old.document_id
          AND new_index.status = 'READY'
          AND new_index.publication_revision >= old_index.publication_revision
      )
  )
