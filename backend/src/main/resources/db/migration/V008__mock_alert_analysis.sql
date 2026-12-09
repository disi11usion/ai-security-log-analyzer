CREATE TABLE alert_analysis (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_id uuid NOT NULL REFERENCES security_alert(id),
    requested_by uuid NOT NULL REFERENCES app_user(id),
    authorization_version bigint NOT NULL,
    request_key uuid NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','RUNNING','SUCCEEDED','FAILED','SKIPPED')),
    evidence_snapshot jsonb NOT NULL CHECK (jsonb_typeof(evidence_snapshot) = 'object'),
    evidence_fingerprint varchar(64) NOT NULL CHECK (evidence_fingerprint ~ '^[0-9a-f]{64}$'),
    model_version varchar(40) NOT NULL,
    prompt_version varchar(40) NOT NULL,
    analysis_result jsonb,
    reason_code varchar(40),
    attempt integer NOT NULL DEFAULT 0 CHECK (attempt BETWEEN 0 AND 3),
    lease_id uuid,
    lease_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    UNIQUE (alert_id, requested_by, request_key),
    CHECK ((status = 'RUNNING') = (lease_id IS NOT NULL AND lease_until IS NOT NULL)),
    CHECK ((status = 'SUCCEEDED') = (analysis_result IS NOT NULL)),
    CHECK ((status IN ('SUCCEEDED','FAILED','SKIPPED')) = (completed_at IS NOT NULL)),
    CHECK ((status IN ('FAILED','SKIPPED')) = (reason_code IS NOT NULL))
);

CREATE INDEX alert_analysis_history_idx ON alert_analysis(alert_id, created_at DESC, id DESC);
CREATE INDEX alert_analysis_queue_idx ON alert_analysis(created_at, id) WHERE status IN ('PENDING','RUNNING');
