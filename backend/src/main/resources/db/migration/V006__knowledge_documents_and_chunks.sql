CREATE TABLE knowledge_document (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title varchar(256) NOT NULL CHECK (btrim(title) <> ''),
    source varchar(1000) NOT NULL CHECK (btrim(source) <> ''),
    license varchar(1000) NOT NULL CHECK (btrim(license) <> ''),
    visibility varchar(16) NOT NULL CHECK (visibility IN ('SHARED', 'RESTRICTED')),
    status varchar(16) NOT NULL DEFAULT 'CHUNKED' CHECK (status IN ('CHUNKED', 'WITHDRAWN', 'DELETED')),
    publication_revision bigint NOT NULL DEFAULT 1 CHECK (publication_revision > 0),
    created_by uuid NOT NULL REFERENCES app_user(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX knowledge_document_recent_idx ON knowledge_document (updated_at DESC, id DESC);
CREATE INDEX knowledge_document_shared_idx ON knowledge_document (updated_at DESC, id DESC)
    WHERE visibility = 'SHARED' AND status = 'CHUNKED';

CREATE TABLE knowledge_version (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id uuid NOT NULL REFERENCES knowledge_document(id),
    version_number integer NOT NULL CHECK (version_number > 0),
    content text NOT NULL CHECK (octet_length(content) <= 262144),
    character_count integer GENERATED ALWAYS AS (char_length(content)) STORED
        CHECK (character_count BETWEEN 1 AND 100000),
    content_hash varchar(64) NOT NULL CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    content_type varchar(16) NOT NULL CHECK (content_type IN ('MARKDOWN', 'TEXT')),
    chunk_count integer NOT NULL CHECK (chunk_count BETWEEN 1 AND 512),
    created_by uuid NOT NULL REFERENCES app_user(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (document_id, version_number),
    UNIQUE (document_id, content_hash),
    UNIQUE (document_id, id)
);

CREATE TABLE knowledge_chunk (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    version_id uuid NOT NULL REFERENCES knowledge_version(id),
    chunk_index integer NOT NULL CHECK (chunk_index BETWEEN 0 AND 511),
    content text NOT NULL CHECK (char_length(content) BETWEEN 1 AND 4096),
    heading_path text[] NOT NULL,
    source_start integer NOT NULL CHECK (source_start >= 0),
    source_end integer NOT NULL CHECK (source_end > source_start),
    character_count integer NOT NULL CHECK (
        character_count = char_length(content) AND character_count = source_end - source_start
    ),
    chunking_strategy varchar(64) NOT NULL,
    strategy_version integer NOT NULL CHECK (strategy_version > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (version_id, chunk_index)
);
