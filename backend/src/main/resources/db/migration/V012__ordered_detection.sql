CREATE TABLE source_detection_state (
    source_id uuid PRIMARY KEY REFERENCES log_source,
    last_received_seq bigint NOT NULL DEFAULT 0,
    last_completed_seq bigint NOT NULL DEFAULT 0,
    watermark timestamptz,
    blocked boolean NOT NULL DEFAULT false,
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (last_completed_seq BETWEEN 0 AND last_received_seq)
);
INSERT INTO source_detection_state(source_id, watermark)
SELECT s.id, max(e.event_time) FROM log_source s LEFT JOIN security_event e ON e.source_id=s.id GROUP BY s.id;

CREATE TABLE ingest_batch (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL REFERENCES source_detection_state,
    batch_seq bigint NOT NULL CHECK (batch_seq > 0),
    actor_id uuid NOT NULL REFERENCES app_user,
    route varchar(32) NOT NULL,
    idempotency_key uuid,
    request_digest char(64) NOT NULL,
    received_count integer NOT NULL CHECK (received_count > 0),
    accepted_count integer NOT NULL CHECK (accepted_count >= 0),
    rejected_count integer NOT NULL CHECK (rejected_count >= 0),
    duplicate_count integer NOT NULL CHECK (duplicate_count >= 0),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (received_count = accepted_count + rejected_count + duplicate_count),
    UNIQUE(source_id, batch_seq),
    UNIQUE(actor_id, route, source_id, idempotency_key),
    UNIQUE(id, source_id),
    UNIQUE(id, source_id, batch_seq)
);

CREATE TABLE detection_task (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    batch_id uuid NOT NULL UNIQUE,
    source_id uuid NOT NULL,
    batch_seq bigint NOT NULL,
    FOREIGN KEY (batch_id,source_id,batch_seq) REFERENCES ingest_batch(id,source_id,batch_seq),
    rule_snapshot_version varchar(64) NOT NULL,
    status varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','RUNNING','SUCCEEDED','FAILED')),
    attempt_count integer NOT NULL DEFAULT 0 CHECK (attempt_count BETWEEN 0 AND 3),
    available_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    lease_id uuid,
    lease_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    started_at timestamptz,
    completed_at timestamptz,
    error_code varchar(32),
    alerts_updated integer CHECK (alerts_updated >= 0),
    counted integer CHECK (counted >= 0),
    too_late integer CHECK (too_late >= 0),
    future_events integer CHECK (future_events >= 0),
    CHECK ((status='SUCCEEDED') = (alerts_updated IS NOT NULL AND counted IS NOT NULL
           AND too_late IS NOT NULL AND future_events IS NOT NULL)),
    UNIQUE(source_id, batch_seq),
    CHECK ((status='RUNNING') = (lease_id IS NOT NULL)),
    CHECK ((status='RUNNING') = (lease_until IS NOT NULL)),
    CHECK ((status IN ('SUCCEEDED','FAILED')) = (completed_at IS NOT NULL)),
    CHECK (status <> 'PENDING' OR attempt_count < 3)
);
CREATE INDEX detection_ready ON detection_task(available_at,id) WHERE status='PENDING';
CREATE INDEX detection_expiry ON detection_task(lease_until,id) WHERE status='RUNNING';

CREATE TABLE detection_retry_audit (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    task_id uuid NOT NULL REFERENCES detection_task,
    actor_id uuid NOT NULL REFERENCES app_user,
    error_code varchar(32) NOT NULL,
    retried_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

ALTER TABLE security_event
    ADD COLUMN batch_id uuid,
    ADD FOREIGN KEY(batch_id,source_id) REFERENCES ingest_batch(id,source_id),
    ADD COLUMN detection_status varchar(20) NOT NULL DEFAULT 'COUNTED'
        CHECK (detection_status IN ('PENDING','COUNTED','TOO_LATE','FUTURE_EVENT_TIME'));
ALTER TABLE security_event ALTER COLUMN detection_status SET DEFAULT 'PENDING';
CREATE INDEX event_batch ON security_event(batch_id) WHERE batch_id IS NOT NULL;
