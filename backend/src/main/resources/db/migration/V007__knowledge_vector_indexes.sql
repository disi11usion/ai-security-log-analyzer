CREATE TABLE embedding_space (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider varchar(48) NOT NULL,
    model varchar(128) NOT NULL,
    model_revision varchar(64) NOT NULL,
    dimensions integer NOT NULL CHECK (dimensions BETWEEN 1 AND 4096),
    metric varchar(16) NOT NULL CHECK (metric = 'COSINE'),
    preprocessor varchar(64) NOT NULL,
    UNIQUE (provider, model, model_revision, dimensions, metric, preprocessor),
    UNIQUE (id, dimensions)
);

CREATE TABLE knowledge_catalog (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    active_space_id uuid NOT NULL REFERENCES embedding_space(id)
);

WITH mock AS (
    INSERT INTO embedding_space (provider, model, model_revision, dimensions, metric, preprocessor)
    VALUES ('mock', 'lexical-hash', '1', 256, 'COSINE', 'unicode-terms-v1') RETURNING id
)
INSERT INTO knowledge_catalog (active_space_id) SELECT id FROM mock;

CREATE TABLE knowledge_index (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id uuid NOT NULL,
    version_id uuid NOT NULL,
    space_id uuid NOT NULL,
    dimensions integer NOT NULL,
    publication_revision bigint NOT NULL CHECK (publication_revision > 0),
    source_id varchar(96) NOT NULL,
    category varchar(16) NOT NULL CHECK (category IN ('ACADEMIC','STANDARD','PLAYBOOK','CUSTOM')),
    status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','INDEXING','READY','FAILED')),
    lease_id uuid,
    lease_until timestamptz,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3),
    available_at timestamptz NOT NULL DEFAULT now(),
    failure_code varchar(48),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid NOT NULL REFERENCES app_user(id),
    FOREIGN KEY (document_id, version_id) REFERENCES knowledge_version(document_id, id),
    FOREIGN KEY (space_id, dimensions) REFERENCES embedding_space(id, dimensions),
    UNIQUE (document_id, version_id, space_id, publication_revision),
    UNIQUE (id, version_id, dimensions),
    UNIQUE (id, document_id, space_id),
    CHECK ((status = 'INDEXING') = (lease_id IS NOT NULL AND lease_until IS NOT NULL))
);

CREATE INDEX knowledge_index_queue_idx ON knowledge_index(available_at, id)
    WHERE status IN ('PENDING','INDEXING');
CREATE UNIQUE INDEX knowledge_chunk_version_id_idx ON knowledge_chunk(version_id, id);

CREATE TABLE knowledge_chunk_embedding (
    index_id uuid NOT NULL,
    version_id uuid NOT NULL,
    dimensions integer NOT NULL,
    chunk_id uuid NOT NULL,
    input_hash varchar(64) NOT NULL CHECK (input_hash ~ '^[0-9a-f]{64}$'),
    embedding vector NOT NULL,
    PRIMARY KEY (index_id, chunk_id),
    FOREIGN KEY (index_id, version_id, dimensions) REFERENCES knowledge_index(id, version_id, dimensions),
    FOREIGN KEY (version_id, chunk_id) REFERENCES knowledge_chunk(version_id, id),
    CHECK (vector_dims(embedding) = dimensions AND vector_norm(embedding) > 0
           AND vector_norm(embedding) < 'Infinity'::double precision)
);

CREATE TABLE knowledge_publication (
    document_id uuid NOT NULL,
    space_id uuid NOT NULL,
    index_id uuid NOT NULL,
    PRIMARY KEY (space_id, document_id),
    FOREIGN KEY (index_id, document_id, space_id) REFERENCES knowledge_index(id, document_id, space_id)
);
