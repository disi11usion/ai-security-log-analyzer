-- Immutable policy revisions. The single pointer also serializes policy changes and scheduling.
CREATE TABLE analysis_policy_revision (
    version bigint PRIMARY KEY CHECK (version > 0),
    enabled boolean NOT NULL,
    ssh boolean NOT NULL,
    requests boolean NOT NULL,
    errors boolean NOT NULL,
    minimum_severity text NOT NULL CHECK (minimum_severity IN ('MEDIUM','HIGH')),
    cooldown_seconds integer NOT NULL CHECK (cooldown_seconds BETWEEN 0 AND 86400),
    min_hit_increase integer NOT NULL CHECK (min_hit_increase BETWEEN 1 AND 10000),
    per_minute integer NOT NULL CHECK (per_minute BETWEEN 1 AND 60),
    daily_limit integer NOT NULL CHECK (daily_limit BETWEEN 0 AND 10000),
    changed_by uuid REFERENCES app_user,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (version = 1 OR changed_by IS NOT NULL),
    CHECK (NOT enabled OR ssh OR (minimum_severity='MEDIUM' AND (requests OR errors)))
);
INSERT INTO analysis_policy_revision(version,enabled,ssh,requests,errors,minimum_severity,
    cooldown_seconds,min_hit_increase,per_minute,daily_limit)
VALUES (1,false,true,true,true,'MEDIUM',300,5,10,100);
CREATE TABLE analysis_policy (
    id smallint PRIMARY KEY CHECK (id=1),
    version bigint NOT NULL REFERENCES analysis_policy_revision
);
INSERT INTO analysis_policy VALUES (1,1);

ALTER TABLE alert_analysis
    ALTER COLUMN requested_by DROP NOT NULL,
    ALTER COLUMN authorization_version DROP NOT NULL,
    ADD COLUMN policy_version bigint REFERENCES analysis_policy_revision,
    ADD COLUMN parent_id uuid REFERENCES alert_analysis,
    ADD COLUMN group_id uuid REFERENCES security_alert,
    ADD COLUMN group_revision char(64),
    ADD COLUMN trigger_kind text NOT NULL DEFAULT 'MANUAL',
    ADD CONSTRAINT analysis_identity CHECK (
        (trigger_kind='AUTO' AND requested_by IS NULL AND authorization_version IS NULL
            AND policy_version IS NOT NULL AND group_id IS NOT NULL AND group_revision IS NOT NULL
            AND group_revision ~ '^[0-9a-f]{64}$' AND parent_id IS NULL)
        OR (trigger_kind='MANUAL' AND requested_by IS NOT NULL AND authorization_version IS NOT NULL
            AND policy_version IS NULL AND group_id IS NULL AND group_revision IS NULL)
    );
CREATE UNIQUE INDEX analysis_auto_revision ON alert_analysis(group_id,group_revision,model_version,prompt_version)
    WHERE trigger_kind='AUTO';
CREATE INDEX analysis_group_time ON alert_analysis(group_id,created_at DESC) WHERE group_id IS NOT NULL;
CREATE TABLE analysis_member (
    analysis_id uuid NOT NULL REFERENCES alert_analysis,
    alert_id uuid NOT NULL REFERENCES security_alert,
    hit_count bigint NOT NULL CHECK (hit_count > 0),
    PRIMARY KEY(analysis_id,alert_id)
);
CREATE INDEX analysis_member_alert ON analysis_member(alert_id,analysis_id);

CREATE TABLE analysis_intent (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    batch_id uuid NOT NULL REFERENCES ingest_batch,
    alert_id uuid NOT NULL REFERENCES security_alert,
    previous_hits bigint,
    hits bigint NOT NULL CHECK (hits > 0),
    policy_version bigint NOT NULL REFERENCES analysis_policy_revision,
    state text NOT NULL CHECK (state IN ('PENDING','QUEUED','SKIPPED','FAILED')),
    reason text,
    analysis_id uuid REFERENCES alert_analysis,
    failures integer NOT NULL DEFAULT 0 CHECK (failures BETWEEN 0 AND 3),
    available_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(batch_id,alert_id),
    CHECK ((state='QUEUED')=(analysis_id IS NOT NULL)),
    CHECK (state NOT IN ('SKIPPED','FAILED') OR reason IS NOT NULL)
);
CREATE INDEX analysis_intent_ready ON analysis_intent(available_at,id) WHERE state='PENDING';
CREATE INDEX analysis_intent_history ON analysis_intent(alert_id,id DESC);

-- A local attempt budget. One admission covers one retrieval and at most one Mock inference.
CREATE TABLE analysis_admission (
    lease_id uuid PRIMARY KEY,
    analysis_id uuid NOT NULL REFERENCES alert_analysis,
    actor_id uuid REFERENCES app_user,
    admitted_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX analysis_admission_time ON analysis_admission(admitted_at);
