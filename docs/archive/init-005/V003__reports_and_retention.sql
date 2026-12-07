CREATE TABLE security_report (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_kind varchar(16) NOT NULL CHECK (report_kind IN ('INVESTIGATION', 'SUMMARY')),
    alert_id uuid REFERENCES security_alert (id),
    scope_from timestamptz,
    scope_to timestamptz,
    generated_at timestamptz NOT NULL DEFAULT now(),
    generated_by uuid NOT NULL REFERENCES app_user (id),
    report_version varchar(64) NOT NULL,
    markdown text NOT NULL CHECK (octet_length(markdown) BETWEEN 1 AND 2097152),
    source_refs jsonb NOT NULL DEFAULT '[]'::jsonb,
    CHECK (jsonb_typeof(source_refs) = 'array' AND octet_length(source_refs::text) <= 131072),
    CHECK ((report_kind = 'INVESTIGATION' AND alert_id IS NOT NULL AND scope_from IS NULL AND scope_to IS NULL)
        OR (report_kind = 'SUMMARY' AND alert_id IS NULL AND scope_from IS NOT NULL
            AND scope_to IS NOT NULL AND scope_to > scope_from))
);
CREATE INDEX security_report_time_idx ON security_report (generated_at DESC, id DESC);
CREATE INDEX security_report_alert_idx ON security_report (alert_id, generated_at DESC) WHERE alert_id IS NOT NULL;

CREATE TABLE retention_policy (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    revision bigint NOT NULL DEFAULT 1 CHECK (revision > 0),
    event_days integer NOT NULL CHECK (event_days > 0),
    audit_days integer NOT NULL CHECK (audit_days > 0),
    request_key_days integer NOT NULL CHECK (request_key_days > 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO retention_policy (singleton, event_days, audit_days, request_key_days)
VALUES (true, 90, 180, 30);

CREATE TABLE retention_cleanup (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    requested_by uuid NOT NULL REFERENCES app_user (id),
    requested_at timestamptz NOT NULL DEFAULT now(),
    policy_revision bigint NOT NULL CHECK (policy_revision > 0),
    event_cutoff timestamptz NOT NULL,
    audit_cutoff timestamptz NOT NULL,
    request_key_cutoff timestamptz NOT NULL,
    deleted_event_count bigint NOT NULL DEFAULT 0 CHECK (deleted_event_count >= 0),
    deleted_audit_count bigint NOT NULL DEFAULT 0 CHECK (deleted_audit_count >= 0),
    deleted_request_key_count bigint NOT NULL DEFAULT 0 CHECK (deleted_request_key_count >= 0),
    cleanup_job_id uuid NOT NULL UNIQUE,
    job_kind varchar(24) GENERATED ALWAYS AS ('RETENTION'::varchar(24)) STORED,
    FOREIGN KEY (cleanup_job_id, job_kind) REFERENCES background_job (id, kind),
    CHECK (event_cutoff <= requested_at AND audit_cutoff <= requested_at AND request_key_cutoff <= requested_at)
);
