INSERT INTO knowledge_document (title, source, license, visibility, created_by)
VALUES (:title, :source, :license, :visibility, :actor)
RETURNING id
