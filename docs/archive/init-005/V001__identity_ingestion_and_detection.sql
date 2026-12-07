CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE app_user (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    login_name varchar(100) NOT NULL,
    password_hash text NOT NULL CHECK (password_hash <> ''),
    enabled boolean NOT NULL DEFAULT true,
    auth_version bigint NOT NULL DEFAULT 1 CHECK (auth_version > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (login_name = btrim(login_name) AND login_name <> '')
);
CREATE UNIQUE INDEX app_user_login_lower_uq ON app_user (lower(login_name));

CREATE TABLE app_role (
    code varchar(16) PRIMARY KEY CHECK (code IN ('ADMIN', 'ANALYST'))
);

CREATE TABLE app_user_role (
    user_id uuid NOT NULL REFERENCES app_user (id),
    role_code varchar(16) NOT NULL REFERENCES app_role (code),
    PRIMARY KEY (user_id, role_code)
);
CREATE INDEX app_user_role_by_role_idx ON app_user_role (role_code, user_id);
INSERT INTO app_role (code) VALUES ('ADMIN'), ('ANALYST');

-- Spring Session JDBC uses epoch milliseconds and a separate attribute store.
CREATE TABLE spring_session (
    primary_id char(36) PRIMARY KEY,
    session_id char(36) NOT NULL UNIQUE,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100)
);
CREATE INDEX spring_session_expiry_idx ON spring_session (expiry_time);
CREATE INDEX spring_session_principal_idx ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id char(36) NOT NULL REFERENCES spring_session (primary_id) ON DELETE CASCADE,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);

CREATE TABLE audit_event (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    request_id uuid NOT NULL,
    actor_kind varchar(16) NOT NULL CHECK (actor_kind IN ('USER', 'INGESTION', 'SYSTEM', 'ANONYMOUS')),
    actor_id uuid,
    action varchar(64) NOT NULL,
    object_type varchar(48),
    object_id varchar(100),
    outcome varchar(16) NOT NULL CHECK (outcome IN ('SUCCESS', 'DENIED', 'FAILURE', 'LIMITED')),
    reason_code varchar(64),
    CHECK ((actor_kind IN ('USER', 'INGESTION')) = (actor_id IS NOT NULL))
);
CREATE INDEX audit_event_time_idx ON audit_event (occurred_at DESC, id DESC);
CREATE INDEX audit_event_request_idx ON audit_event (request_id, id);

CREATE TABLE background_job (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    kind varchar(24) NOT NULL CHECK (kind IN ('DETECTION', 'KNOWLEDGE_INDEX', 'ANALYSIS', 'RETENTION')),
    state varchar(16) NOT NULL DEFAULT 'PENDING'
        CHECK (state IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
    request_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    run_after timestamptz NOT NULL DEFAULT now(),
    finished_at timestamptz,
    attempt_no integer NOT NULL DEFAULT 0 CHECK (attempt_no >= 0),
    retry_cycle integer NOT NULL DEFAULT 1 CHECK (retry_cycle > 0),
    attempts_in_cycle integer NOT NULL DEFAULT 0 CHECK (attempts_in_cycle BETWEEN 0 AND attempt_no),
    lease_owner uuid,
    lease_until timestamptz,
    reason_code varchar(64),
    UNIQUE (id, kind),
    CHECK (state <> 'SKIPPED' OR kind = 'ANALYSIS'),
    CHECK ((state = 'RUNNING') = (lease_owner IS NOT NULL AND lease_until IS NOT NULL)),
    CHECK ((lease_owner IS NULL) = (lease_until IS NULL)),
    CHECK (state <> 'RUNNING' OR attempt_no > 0),
    CHECK ((state IN ('SUCCEEDED', 'FAILED', 'SKIPPED')) = (finished_at IS NOT NULL)),
    CHECK (state NOT IN ('FAILED', 'SKIPPED') OR reason_code IS NOT NULL)
);
CREATE INDEX background_job_queue_idx ON background_job (kind, run_after, id) WHERE state = 'PENDING';
CREATE INDEX background_job_lease_idx ON background_job (lease_until, id) WHERE state = 'RUNNING';

CREATE TABLE job_attempt (
    job_id uuid NOT NULL REFERENCES background_job (id),
    attempt_no integer NOT NULL CHECK (attempt_no > 0),
    retry_cycle integer NOT NULL CHECK (retry_cycle > 0),
    started_at timestamptz NOT NULL,
    finished_at timestamptz,
    outcome varchar(16) CHECK (outcome IN ('SUCCEEDED', 'FAILED', 'SKIPPED', 'LEASE_EXPIRED')),
    reason_code varchar(64),
    PRIMARY KEY (job_id, attempt_no),
    CHECK ((finished_at IS NULL) = (outcome IS NULL)),
    CHECK (finished_at IS NULL OR finished_at >= started_at)
);

CREATE TABLE log_source (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(120) NOT NULL CHECK (btrim(name) <> ''),
    format varchar(16) NOT NULL CHECK (format IN ('SSH_AUTH', 'NGINX', 'JSON')),
    default_timezone varchar(64) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    config_version bigint NOT NULL DEFAULT 1 CHECK (config_version > 0),
    last_accepted_sequence bigint NOT NULL DEFAULT 0 CHECK (last_accepted_sequence >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE source_credential (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL REFERENCES log_source (id),
    principal_id uuid NOT NULL,
    secret_mac bytea NOT NULL CHECK (octet_length(secret_mac) = 32),
    mac_key_version integer NOT NULL CHECK (mac_key_version > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz,
    CHECK (revoked_at IS NULL OR revoked_at >= created_at)
);
CREATE INDEX source_credential_source_idx ON source_credential (source_id, created_at DESC);
CREATE UNIQUE INDEX source_credential_active_uq
    ON source_credential (source_id, principal_id) WHERE revoked_at IS NULL;

CREATE TABLE source_detection_state (
    source_id uuid PRIMARY KEY REFERENCES log_source (id),
    next_sequence bigint NOT NULL DEFAULT 1 CHECK (next_sequence > 0),
    watermark timestamptz
);

CREATE TABLE ingest_batch (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL REFERENCES log_source (id),
    source_sequence bigint CHECK (source_sequence > 0),
    source_config_version bigint NOT NULL CHECK (source_config_version > 0),
    parser_version varchar(64) NOT NULL,
    parsed_timezone varchar(64) NOT NULL,
    reference_date date,
    actor_kind varchar(16) NOT NULL CHECK (actor_kind IN ('USER', 'INGESTION')),
    actor_id uuid NOT NULL,
    request_id uuid NOT NULL,
    received_at timestamptz NOT NULL,
    status varchar(16) NOT NULL CHECK (status IN ('COMPLETED', 'PARTIAL', 'FAILED')),
    received_count integer NOT NULL CHECK (received_count > 0),
    accepted_count integer NOT NULL CHECK (accepted_count >= 0),
    rejected_count integer NOT NULL CHECK (rejected_count >= 0),
    duplicate_count integer NOT NULL CHECK (duplicate_count >= 0),
    errors jsonb NOT NULL DEFAULT '[]'::jsonb,
    errors_truncated boolean NOT NULL DEFAULT false,
    detection_job_id uuid UNIQUE,
    detection_kind varchar(24) GENERATED ALWAYS AS ('DETECTION'::varchar(24)) STORED,
    lateness_seconds integer NOT NULL CHECK (lateness_seconds >= 0),
    future_tolerance_seconds integer NOT NULL CHECK (future_tolerance_seconds >= 0),
    detection_summary jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(detection_summary) = 'object'),
    FOREIGN KEY (detection_job_id, detection_kind) REFERENCES background_job (id, kind),
    UNIQUE (source_id, id),
    UNIQUE (source_id, actor_kind, actor_id, id),
    UNIQUE (source_id, source_sequence),
    CHECK (received_count = accepted_count + rejected_count + duplicate_count),
    CHECK (jsonb_typeof(errors) = 'array' AND jsonb_array_length(errors) <= 100),
    CHECK ((accepted_count > 0) = (source_sequence IS NOT NULL)),
    CHECK ((accepted_count > 0) = (detection_job_id IS NOT NULL)),
    CHECK (status = CASE
        WHEN rejected_count = 0 THEN 'COMPLETED'
        WHEN accepted_count = 0 THEN 'FAILED'
        ELSE 'PARTIAL'
    END)
);
CREATE INDEX ingest_batch_source_time_idx ON ingest_batch (source_id, received_at DESC, id DESC);

CREATE TABLE ingest_request_key (
    actor_kind varchar(16) NOT NULL CHECK (actor_kind IN ('USER', 'INGESTION')),
    actor_id uuid NOT NULL,
    source_id uuid NOT NULL,
    route varchar(12) NOT NULL CHECK (route IN ('UPLOAD', 'BATCH')),
    mac_key_version integer NOT NULL DEFAULT 1 CHECK (mac_key_version > 0),
    key_mac bytea NOT NULL CHECK (octet_length(key_mac) = 32),
    body_mac bytea NOT NULL CHECK (octet_length(body_mac) = 32),
    batch_id uuid NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (actor_kind, actor_id, source_id, route, key_mac),
    FOREIGN KEY (source_id, actor_kind, actor_id, batch_id)
        REFERENCES ingest_batch (source_id, actor_kind, actor_id, id),
    CHECK ((actor_kind = 'USER' AND route = 'UPLOAD') OR (actor_kind = 'INGESTION' AND route = 'BATCH'))
);
CREATE INDEX ingest_request_key_expiry_idx ON ingest_request_key (expires_at);

CREATE TABLE security_event (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL,
    batch_id uuid NOT NULL,
    event_time timestamptz NOT NULL,
    ingested_at timestamptz NOT NULL,
    external_event_id varchar(256),
    event_timezone varchar(64),
    event_type varchar(64) NOT NULL CHECK (btrim(event_type) <> ''),
    severity varchar(16) NOT NULL CHECK (severity IN ('UNKNOWN', 'INFO', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    source_ip inet,
    destination_ip inet,
    username varchar(256),
    http_method varchar(32),
    http_status smallint CHECK (http_status BETWEEN 100 AND 599),
    request_path varchar(2048),
    message text CHECK (octet_length(message) <= 8192),
    raw_log text CHECK (octet_length(raw_log) <= 32768),
    attributes jsonb NOT NULL DEFAULT '{}'::jsonb,
    parser_version varchar(64) NOT NULL,
    detection_disposition varchar(24) CHECK (detection_disposition IN ('ELIGIBLE', 'TOO_LATE', 'FUTURE_EVENT_TIME')),
    FOREIGN KEY (source_id, batch_id) REFERENCES ingest_batch (source_id, id),
    UNIQUE (source_id, id),
    CHECK (source_ip IS NULL OR masklen(source_ip) = CASE family(source_ip) WHEN 4 THEN 32 ELSE 128 END),
    CHECK (destination_ip IS NULL OR masklen(destination_ip) = CASE family(destination_ip) WHEN 4 THEN 32 ELSE 128 END),
    CHECK (jsonb_typeof(attributes) = 'object' AND octet_length(attributes::text) <= 32768)
);
CREATE INDEX security_event_batch_idx ON security_event (source_id, batch_id, event_time, id);
CREATE INDEX security_event_time_idx ON security_event (event_time DESC, id DESC);
CREATE INDEX security_event_source_time_idx ON security_event (source_id, event_time DESC, id DESC);
CREATE INDEX security_event_ip_time_idx ON security_event (source_ip, event_time DESC, id DESC) WHERE source_ip IS NOT NULL;
CREATE INDEX security_event_severity_time_idx ON security_event (severity, event_time DESC, id DESC);
CREATE INDEX security_event_type_time_idx ON security_event (event_type, event_time DESC, id DESC);
CREATE INDEX security_event_ingested_idx ON security_event (ingested_at, id);
CREATE INDEX security_event_message_trgm_idx ON security_event USING gin (message gin_trgm_ops);

CREATE TABLE source_event_key (
    source_id uuid NOT NULL REFERENCES log_source (id),
    mac_key_version integer NOT NULL DEFAULT 1 CHECK (mac_key_version > 0),
    external_id_mac bytea NOT NULL CHECK (octet_length(external_id_mac) = 32),
    event_body_mac bytea NOT NULL CHECK (octet_length(event_body_mac) = 32),
    first_batch_id uuid NOT NULL,
    first_ingested_at timestamptz NOT NULL,
    PRIMARY KEY (source_id, external_id_mac),
    FOREIGN KEY (source_id, first_batch_id) REFERENCES ingest_batch (source_id, id)
);
CREATE INDEX source_event_key_batch_idx ON source_event_key (source_id, first_batch_id);

CREATE TABLE detection_rule (
    id varchar(32) PRIMARY KEY,
    name varchar(120) NOT NULL,
    active_version_id uuid
);

CREATE TABLE detection_rule_version (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_id varchar(32) NOT NULL REFERENCES detection_rule (id),
    version_no integer NOT NULL CHECK (version_no > 0),
    enabled boolean NOT NULL,
    threshold integer NOT NULL CHECK (threshold > 0),
    window_seconds integer NOT NULL CHECK (window_seconds > 0),
    severity varchar(16) NOT NULL CHECK (severity IN ('INFO', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid REFERENCES app_user (id),
    UNIQUE (rule_id, version_no),
    UNIQUE (rule_id, id)
);
ALTER TABLE detection_rule ADD CONSTRAINT detection_rule_active_version_fk
    FOREIGN KEY (id, active_version_id) REFERENCES detection_rule_version (rule_id, id);

CREATE TABLE batch_rule_version (
    batch_id uuid NOT NULL REFERENCES ingest_batch (id),
    rule_id varchar(32) NOT NULL,
    rule_version_id uuid NOT NULL,
    PRIMARY KEY (batch_id, rule_id),
    FOREIGN KEY (rule_id, rule_version_id) REFERENCES detection_rule_version (rule_id, id)
);
CREATE INDEX batch_rule_version_lookup_idx ON batch_rule_version (rule_id, rule_version_id);

CREATE TABLE detection_window (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_version_id uuid NOT NULL REFERENCES detection_rule_version (id),
    source_id uuid NOT NULL REFERENCES log_source (id),
    group_ip inet NOT NULL CHECK (masklen(group_ip) = CASE family(group_ip) WHEN 4 THEN 32 ELSE 128 END),
    window_start timestamptz NOT NULL,
    window_end timestamptz NOT NULL,
    hit_count bigint NOT NULL DEFAULT 0 CHECK (hit_count >= 0),
    UNIQUE (rule_version_id, source_id, group_ip, window_start),
    UNIQUE (source_id, id, window_start),
    UNIQUE (source_id, id),
    CHECK (window_end > window_start)
);
CREATE INDEX detection_window_source_time_idx ON detection_window (source_id, window_start DESC, id DESC);

CREATE TABLE window_hit (
    window_id uuid NOT NULL,
    source_id uuid NOT NULL,
    event_id uuid NOT NULL,
    live_event_id uuid,
    event_time timestamptz NOT NULL,
    event_type varchar(64) NOT NULL,
    PRIMARY KEY (window_id, event_id),
    FOREIGN KEY (source_id, window_id) REFERENCES detection_window (source_id, id),
    FOREIGN KEY (source_id, live_event_id) REFERENCES security_event (source_id, id)
        ON DELETE SET NULL (live_event_id),
    CHECK (live_event_id IS NULL OR live_event_id = event_id)
);
CREATE INDEX window_hit_live_event_idx ON window_hit (source_id, live_event_id) WHERE live_event_id IS NOT NULL;

CREATE TABLE security_alert (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    window_id uuid NOT NULL UNIQUE,
    source_id uuid NOT NULL,
    window_start timestamptz NOT NULL,
    state varchar(16) NOT NULL DEFAULT 'OPEN' CHECK (state IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'FALSE_POSITIVE')),
    state_revision bigint NOT NULL DEFAULT 0 CHECK (state_revision >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (source_id, window_id, window_start) REFERENCES detection_window (source_id, id, window_start)
);
CREATE INDEX security_alert_time_idx ON security_alert (window_start DESC, id DESC);
CREATE INDEX security_alert_state_time_idx ON security_alert (state, window_start DESC, id DESC);
CREATE INDEX security_alert_source_time_idx ON security_alert (source_id, window_start DESC, id DESC);

CREATE TABLE alert_transition (
    alert_id uuid NOT NULL REFERENCES security_alert (id),
    revision bigint NOT NULL CHECK (revision > 0),
    actor_id uuid NOT NULL REFERENCES app_user (id),
    request_id uuid NOT NULL,
    from_state varchar(16) NOT NULL,
    to_state varchar(16) NOT NULL,
    reason varchar(1000),
    changed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (alert_id, revision),
    CHECK ((from_state = 'OPEN' AND to_state = 'INVESTIGATING')
        OR (from_state = 'INVESTIGATING' AND to_state IN ('RESOLVED', 'FALSE_POSITIVE'))
        OR (from_state IN ('RESOLVED', 'FALSE_POSITIVE') AND to_state = 'OPEN')),
    CHECK (to_state NOT IN ('RESOLVED', 'FALSE_POSITIVE') OR (reason IS NOT NULL AND btrim(reason) <> ''))
);

INSERT INTO detection_rule (id, name) VALUES
    ('RULE-SSH-001', 'SSH authentication failures'),
    ('RULE-HTTP-001', 'HTTP request rate'),
    ('RULE-HTTP-002', 'HTTP 4xx rate');

INSERT INTO detection_rule_version (rule_id, version_no, enabled, threshold, window_seconds, severity) VALUES
    ('RULE-SSH-001', 1, true, 5, 300, 'HIGH'),
    ('RULE-HTTP-001', 1, true, 120, 60, 'MEDIUM'),
    ('RULE-HTTP-002', 1, true, 20, 300, 'MEDIUM');

UPDATE detection_rule AS rule
SET active_version_id = version.id
FROM detection_rule_version AS version
WHERE version.rule_id = rule.id AND version.version_no = 1;
