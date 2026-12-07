CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE embedding_space (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider varchar(64) NOT NULL,
    model varchar(128) NOT NULL,
    model_revision varchar(128) NOT NULL,
    dimensions integer NOT NULL CHECK (dimensions BETWEEN 1 AND 16000),
    metric varchar(16) NOT NULL CHECK (metric = 'COSINE'),
    preprocessing_version varchar(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (provider, model, model_revision, dimensions, metric, preprocessing_version),
    UNIQUE (id, dimensions)
);

CREATE TABLE knowledge_catalog (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    active_space_id uuid REFERENCES embedding_space (id),
    revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0)
);
INSERT INTO knowledge_catalog (singleton) VALUES (true);

CREATE TABLE knowledge_document (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    publication_revision bigint NOT NULL DEFAULT 0 CHECK (publication_revision >= 0),
    created_by uuid NOT NULL REFERENCES app_user (id),
    created_at timestamptz NOT NULL DEFAULT now(),
    withdrawn_at timestamptz,
    deleted_at timestamptz,
    CHECK (deleted_at IS NULL OR withdrawn_at IS NOT NULL)
);

CREATE TABLE knowledge_version (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id uuid NOT NULL REFERENCES knowledge_document (id),
    version_no integer NOT NULL CHECK (version_no > 0),
    title varchar(256) NOT NULL CHECK (btrim(title) <> ''),
    provenance varchar(1000) NOT NULL CHECK (btrim(provenance) <> ''),
    license_note varchar(1000) NOT NULL CHECK (btrim(license_note) <> ''),
    source_updated_at timestamptz,
    data_class varchar(24) NOT NULL CHECK (data_class IN ('LOCAL_ONLY', 'SYNTHETIC', 'AUTHORIZED_PUBLIC')),
    content_text text CHECK (octet_length(content_text) <= 10485760),
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid NOT NULL REFERENCES app_user (id),
    UNIQUE (document_id, version_no),
    UNIQUE (document_id, id)
);

CREATE TABLE knowledge_index (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id uuid NOT NULL,
    version_id uuid NOT NULL,
    space_id uuid NOT NULL REFERENCES embedding_space (id),
    publication_revision bigint NOT NULL CHECK (publication_revision >= 0),
    chunker_version varchar(64) NOT NULL,
    index_job_id uuid NOT NULL UNIQUE,
    job_kind varchar(24) GENERATED ALWAYS AS ('KNOWLEDGE_INDEX'::varchar(24)) STORED,
    ready_at timestamptz,
    FOREIGN KEY (document_id, version_id) REFERENCES knowledge_version (document_id, id),
    FOREIGN KEY (index_job_id, job_kind) REFERENCES background_job (id, kind),
    UNIQUE (document_id, space_id, id),
    UNIQUE (id, space_id)
);
CREATE INDEX knowledge_index_version_idx ON knowledge_index (document_id, version_id);
CREATE INDEX knowledge_index_space_idx ON knowledge_index (space_id, id);

CREATE TABLE knowledge_chunk (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    index_id uuid NOT NULL,
    space_id uuid NOT NULL,
    dimensions integer NOT NULL,
    ordinal integer NOT NULL CHECK (ordinal >= 0),
    start_offset integer NOT NULL CHECK (start_offset >= 0),
    end_offset integer NOT NULL CHECK (end_offset > start_offset),
    chunk_text text CHECK (octet_length(chunk_text) <= 32768),
    embedding vector,
    FOREIGN KEY (index_id, space_id) REFERENCES knowledge_index (id, space_id),
    FOREIGN KEY (space_id, dimensions) REFERENCES embedding_space (id, dimensions),
    UNIQUE (index_id, ordinal),
    CHECK (embedding IS NULL OR (
        chunk_text IS NOT NULL AND vector_dims(embedding) = dimensions
        AND vector_norm(embedding) > 0 AND vector_norm(embedding) < 'Infinity'::double precision
    ))
);
CREATE INDEX knowledge_chunk_space_idx ON knowledge_chunk (space_id, index_id);

CREATE TABLE knowledge_publication (
    document_id uuid NOT NULL,
    space_id uuid NOT NULL,
    index_id uuid NOT NULL,
    published_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (document_id, space_id),
    FOREIGN KEY (document_id, space_id, index_id) REFERENCES knowledge_index (document_id, space_id, id)
);
CREATE INDEX knowledge_publication_space_idx ON knowledge_publication (space_id, document_id);

CREATE TABLE ai_analysis (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_id uuid NOT NULL REFERENCES security_alert (id),
    requested_by uuid NOT NULL REFERENCES app_user (id),
    prior_analysis_id uuid,
    analysis_job_id uuid NOT NULL UNIQUE,
    job_kind varchar(24) GENERATED ALWAYS AS ('ANALYSIS'::varchar(24)) STORED,
    created_at timestamptz NOT NULL DEFAULT now(),
    prompt_version varchar(64) NOT NULL,
    model_config_version varchar(64) NOT NULL,
    rule_context jsonb NOT NULL CHECK (jsonb_typeof(rule_context) = 'object'),
    candidate_log_ids uuid[] NOT NULL CHECK (cardinality(candidate_log_ids) <= 20),
    retrieval_space_id uuid,
    retrieval_dimensions integer,
    query_embedding vector,
    successful_call_id uuid,
    result jsonb,
    UNIQUE (alert_id, id),
    UNIQUE (alert_id, requested_by, id),
    FOREIGN KEY (alert_id, prior_analysis_id) REFERENCES ai_analysis (alert_id, id),
    FOREIGN KEY (analysis_job_id, job_kind) REFERENCES background_job (id, kind),
    FOREIGN KEY (retrieval_space_id, retrieval_dimensions) REFERENCES embedding_space (id, dimensions) MATCH FULL,
    CHECK (prior_analysis_id IS NULL OR prior_analysis_id <> id),
    CHECK (array_position(candidate_log_ids, NULL::uuid) IS NULL),
    CHECK ((query_embedding IS NULL) = (retrieval_space_id IS NULL)),
    CHECK (query_embedding IS NULL OR (
        vector_dims(query_embedding) = retrieval_dimensions
        AND vector_norm(query_embedding) > 0 AND vector_norm(query_embedding) < 'Infinity'::double precision
    )),
    CHECK ((successful_call_id IS NULL) = (result IS NULL)),
    CHECK (result IS NULL OR (jsonb_typeof(result) = 'object' AND octet_length(result::text) <= 65536))
);
CREATE INDEX ai_analysis_alert_time_idx ON ai_analysis (alert_id, created_at DESC, id DESC);
CREATE INDEX ai_analysis_requester_idx ON ai_analysis (requested_by, created_at DESC);

CREATE TABLE analysis_request_key (
    requested_by uuid NOT NULL REFERENCES app_user (id),
    alert_id uuid NOT NULL,
    route varchar(12) NOT NULL CHECK (route IN ('CREATE', 'RETRY')),
    mac_key_version integer NOT NULL DEFAULT 1 CHECK (mac_key_version > 0),
    key_mac bytea NOT NULL CHECK (octet_length(key_mac) = 32),
    body_mac bytea NOT NULL CHECK (octet_length(body_mac) = 32),
    analysis_id uuid NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (requested_by, alert_id, route, key_mac),
    FOREIGN KEY (alert_id, requested_by, analysis_id) REFERENCES ai_analysis (alert_id, requested_by, id)
);
CREATE INDEX analysis_request_key_expiry_idx ON analysis_request_key (expires_at);

CREATE TABLE model_budget_period (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    period_kind varchar(8) NOT NULL CHECK (period_kind IN ('DAY', 'MONTH')),
    starts_on date NOT NULL,
    request_limit bigint NOT NULL CHECK (request_limit > 0),
    token_limit bigint NOT NULL CHECK (token_limit > 0),
    usd_limit numeric(24, 9) CHECK (usd_limit > 0 AND usd_limit < 'Infinity'::numeric),
    reserved_requests bigint NOT NULL DEFAULT 0 CHECK (reserved_requests >= 0),
    settled_requests bigint NOT NULL DEFAULT 0 CHECK (settled_requests >= 0),
    reserved_tokens bigint NOT NULL DEFAULT 0 CHECK (reserved_tokens >= 0),
    settled_tokens bigint NOT NULL DEFAULT 0 CHECK (settled_tokens >= 0),
    reserved_usd numeric(24, 9) NOT NULL DEFAULT 0 CHECK (reserved_usd >= 0 AND reserved_usd < 'Infinity'::numeric),
    settled_usd numeric(24, 9) NOT NULL DEFAULT 0 CHECK (settled_usd >= 0 AND settled_usd < 'Infinity'::numeric),
    UNIQUE (period_kind, starts_on),
    UNIQUE (id, period_kind),
    CHECK (period_kind <> 'MONTH' OR EXTRACT(DAY FROM starts_on) = 1)
);

CREATE TABLE model_dispatch_gate (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    paused boolean NOT NULL DEFAULT true,
    concurrency_limit integer NOT NULL CHECK (concurrency_limit > 0),
    pause_reason varchar(64)
);
INSERT INTO model_dispatch_gate (singleton, concurrency_limit, pause_reason)
VALUES (true, 1, 'LIVE_NOT_ENABLED');

CREATE TABLE model_call (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    operation_id uuid NOT NULL,
    attempt_no smallint NOT NULL CHECK (attempt_no BETWEEN 1 AND 3),
    purpose varchar(24) NOT NULL CHECK (purpose IN ('CHAT', 'QUERY_EMBEDDING', 'DOCUMENT_EMBEDDING')),
    mode varchar(8) NOT NULL CHECK (mode IN ('MOCK', 'LIVE')),
    analysis_id uuid REFERENCES ai_analysis (id),
    index_id uuid REFERENCES knowledge_index (id),
    job_id uuid,
    job_attempt_no integer,
    provider varchar(64) NOT NULL,
    model varchar(128) NOT NULL,
    price_version varchar(64),
    input_usd_per_million numeric(24, 9)
        CHECK (input_usd_per_million >= 0 AND input_usd_per_million < 'Infinity'::numeric),
    output_usd_per_million numeric(24, 9)
        CHECK (output_usd_per_million >= 0 AND output_usd_per_million < 'Infinity'::numeric),
    input_token_cap integer NOT NULL CHECK (input_token_cap > 0),
    billable_output_token_cap integer NOT NULL CHECK (billable_output_token_cap >= 0),
    reserved_usd numeric(24, 9) CHECK (reserved_usd >= 0 AND reserved_usd < 'Infinity'::numeric),
    billed_input_tokens integer CHECK (billed_input_tokens >= 0),
    billed_output_tokens integer CHECK (billed_output_tokens >= 0),
    billed_usd numeric(24, 9) CHECK (billed_usd >= 0 AND billed_usd < 'Infinity'::numeric),
    day_budget_id bigint,
    day_budget_kind varchar(8) GENERATED ALWAYS AS ('DAY'::varchar(8)) STORED,
    month_budget_id bigint,
    month_budget_kind varchar(8) GENERATED ALWAYS AS ('MONTH'::varchar(8)) STORED,
    state varchar(16) NOT NULL CHECK (state IN ('RESERVED', 'SENDING', 'SETTLED', 'RELEASED', 'USAGE_UNKNOWN')),
    outcome_code varchar(64),
    provider_request_id varchar(128),
    created_at timestamptz NOT NULL DEFAULT now(),
    dispatch_deadline timestamptz NOT NULL,
    sent_at timestamptz,
    finalized_at timestamptz,
    duration_ms integer CHECK (duration_ms >= 0),
    UNIQUE (operation_id, attempt_no),
    UNIQUE (analysis_id, id),
    FOREIGN KEY (job_id, job_attempt_no) REFERENCES job_attempt (job_id, attempt_no) MATCH FULL,
    FOREIGN KEY (day_budget_id, day_budget_kind) REFERENCES model_budget_period (id, period_kind),
    FOREIGN KEY (month_budget_id, month_budget_kind) REFERENCES model_budget_period (id, period_kind),
    CHECK (mode <> 'MOCK' OR (day_budget_id IS NULL AND month_budget_id IS NULL)),
    CHECK (mode <> 'LIVE' OR (day_budget_id IS NOT NULL AND month_budget_id IS NOT NULL AND day_budget_id <> month_budget_id)),
    CHECK (purpose <> 'CHAT' OR (analysis_id IS NOT NULL AND index_id IS NULL)),
    CHECK (purpose <> 'DOCUMENT_EMBEDDING' OR (index_id IS NOT NULL AND analysis_id IS NULL)),
    CHECK (purpose <> 'QUERY_EMBEDDING' OR index_id IS NULL),
    CHECK ((price_version IS NULL) = (input_usd_per_million IS NULL)),
    CHECK ((price_version IS NULL) = (output_usd_per_million IS NULL)),
    CHECK ((state IN ('SETTLED', 'RELEASED', 'USAGE_UNKNOWN')) = (finalized_at IS NOT NULL)),
    CHECK (state <> 'RESERVED' OR sent_at IS NULL),
    CHECK (state NOT IN ('SENDING', 'SETTLED', 'USAGE_UNKNOWN') OR sent_at IS NOT NULL),
    CHECK (dispatch_deadline > created_at)
);
CREATE INDEX model_call_live_dispatch_idx ON model_call (dispatch_deadline, id)
    WHERE mode = 'LIVE' AND state IN ('RESERVED', 'SENDING');
CREATE INDEX model_call_unreconciled_idx ON model_call (created_at, id) WHERE state = 'USAGE_UNKNOWN';
CREATE INDEX model_call_index_idx ON model_call (index_id, created_at);
CREATE INDEX model_call_job_attempt_idx ON model_call (job_id, job_attempt_no);
CREATE INDEX model_call_day_budget_idx ON model_call (day_budget_id, state);
CREATE INDEX model_call_month_budget_idx ON model_call (month_budget_id, state);

ALTER TABLE ai_analysis ADD CONSTRAINT ai_analysis_successful_call_fk
    FOREIGN KEY (id, successful_call_id) REFERENCES model_call (analysis_id, id);

CREATE TABLE analysis_context_item (
    call_id uuid NOT NULL REFERENCES model_call (id),
    alias varchar(40) NOT NULL CHECK (btrim(alias) <> ''),
    log_id uuid,
    chunk_id uuid REFERENCES knowledge_chunk (id),
    PRIMARY KEY (call_id, alias),
    UNIQUE (call_id, log_id),
    UNIQUE (call_id, chunk_id),
    CHECK ((log_id IS NULL) <> (chunk_id IS NULL))
);
CREATE INDEX analysis_context_item_chunk_idx ON analysis_context_item (chunk_id) WHERE chunk_id IS NOT NULL;
