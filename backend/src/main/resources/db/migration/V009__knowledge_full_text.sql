ALTER TABLE knowledge_chunk ADD COLUMN search_vector tsvector;

CREATE FUNCTION knowledge_chunk_search_vector() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    document_title text;
BEGIN
    SELECT d.title INTO STRICT document_title
    FROM knowledge_version v JOIN knowledge_document d ON d.id = v.document_id
    WHERE v.id = NEW.version_id;

    NEW.search_vector :=
        setweight(to_tsvector('english', document_title), 'A') ||
        setweight(to_tsvector('english', array_to_string(NEW.heading_path, ' ')), 'B') ||
        setweight(to_tsvector('english', NEW.content), 'C');
    RETURN NEW;
END
$$;

CREATE TRIGGER knowledge_chunk_search_vector_write
    BEFORE INSERT OR UPDATE OF version_id, heading_path, content ON knowledge_chunk
    FOR EACH ROW EXECUTE FUNCTION knowledge_chunk_search_vector();

UPDATE knowledge_chunk SET content = content;
ALTER TABLE knowledge_chunk ALTER COLUMN search_vector SET NOT NULL;
CREATE INDEX knowledge_chunk_search_vector_idx ON knowledge_chunk USING GIN(search_vector);
