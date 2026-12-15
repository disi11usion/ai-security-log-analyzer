-- Internal coverage assertions only. Importing a batch never asserts coverage.
CREATE TABLE anomaly_coverage (
    source_id uuid NOT NULL REFERENCES source_detection_state,
    window_start timestamptz NOT NULL,
    coverage text NOT NULL CHECK (coverage IN ('COMPLETE','MISSING','INCOMPLETE')),
    proof text NOT NULL CHECK (proof='SYNTHETIC'),
    PRIMARY KEY(source_id,window_start),
    CHECK (window_start=date_bin(interval '5 minutes',window_start,timestamptz '2000-01-01Z'))
);

CREATE TABLE anomaly_window (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_id uuid NOT NULL,
    window_start timestamptz NOT NULL,
    batch_id uuid NOT NULL,
    revision int NOT NULL CHECK (revision>0),
    available_at timestamptz NOT NULL,
    watermark timestamptz NOT NULL,
    coverage text NOT NULL CHECK (coverage IN ('COMPLETE','COMPLETE_ZERO','MISSING','INCOMPLETE')),
    ssh bigint, requests bigint, errors bigint,
    policy_version text NOT NULL,
    window_minutes int NOT NULL CHECK (window_minutes=5),
    lookback_days int NOT NULL CHECK (lookback_days>0),
    minimum_samples int NOT NULL CHECK (minimum_samples>=2),
    tolerance double precision NOT NULL CHECK (tolerance>=0),
    threshold double precision NOT NULL CHECK (threshold>0),
    algorithm text NOT NULL,
    history_ids bigint[] NOT NULL,
    FOREIGN KEY(source_id,window_start) REFERENCES anomaly_coverage,
    FOREIGN KEY(batch_id,source_id) REFERENCES ingest_batch(id,source_id),
    UNIQUE(source_id,policy_version,window_start,revision),
    UNIQUE(batch_id,policy_version,window_start),
    CHECK (least(available_at,watermark)>=window_start+interval '5 minutes'),
    CHECK (CASE WHEN coverage IN ('COMPLETE','COMPLETE_ZERO') THEN
        num_nonnulls(ssh,requests,errors)=3 AND ssh>=0 AND requests>=errors AND errors>=0
        AND (coverage<>'COMPLETE_ZERO' OR (ssh=0 AND requests=0))
        ELSE num_nonnulls(ssh,requests,errors)=0 END)
);
CREATE INDEX anomaly_history ON anomaly_window(source_id,policy_version,window_start,revision DESC);
CREATE INDEX anomaly_counted ON security_event(source_id,event_time) WHERE detection_status='COUNTED';

CREATE TABLE anomaly_evidence (
    window_id bigint NOT NULL REFERENCES anomaly_window,
    event_id uuid NOT NULL REFERENCES security_event,
    PRIMARY KEY(window_id,event_id)
);
CREATE TABLE anomaly_result (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    window_id bigint NOT NULL REFERENCES anomaly_window,
    metric text NOT NULL CHECK (metric IN ('SSH_FAILURES','HTTP_REQUESTS','HTTP_4XX')),
    observed bigint CHECK (observed>=0),
    samples int NOT NULL CHECK (samples>=0),
    mean double precision,
    deviation double precision,
    delta double precision,
    score double precision,
    outcome text NOT NULL CHECK (outcome IN ('MISSING','INCOMPLETE','INSUFFICIENT_HISTORY','ZERO_VARIANCE','NORMAL','ANOMALY')),
    UNIQUE(window_id,metric),
    CHECK ((outcome IN ('NORMAL','ANOMALY'))=(score IS NOT NULL)),
    CHECK ((outcome IN ('MISSING','INCOMPLETE'))=(observed IS NULL)),
    CHECK (score IS NULL OR (score>'-Infinity'::float8 AND score<'Infinity'::float8 AND deviation>0))
);
-- A statistical alert is scoped to the whole source, with no invented IP address.
ALTER TABLE security_alert ALTER COLUMN source_ip DROP NOT NULL,
    ADD COLUMN statistical_result uuid REFERENCES anomaly_result,
    ADD CONSTRAINT alert_scope CHECK (
      (source_ip IS NOT NULL AND statistical_result IS NULL AND rule_code NOT LIKE 'ANO-%') OR
      (source_ip IS NULL AND statistical_result IS NOT NULL AND rule_code IN ('ANO-SSH-001','ANO-HTTP-001','ANO-HTTP-002')));
CREATE UNIQUE INDEX statistical_alert ON security_alert(source_id,rule_code,window_start) WHERE source_ip IS NULL;
CREATE TABLE anomaly_link (
    result_id uuid NOT NULL REFERENCES anomaly_result,
    alert_id uuid NOT NULL REFERENCES security_alert,
    PRIMARY KEY(result_id,alert_id)
);
CREATE INDEX anomaly_link_alert ON anomaly_link(alert_id,result_id);
