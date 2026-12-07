CREATE TABLE log_source (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_key varchar(80) NOT NULL UNIQUE
);

CREATE TABLE security_event (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL REFERENCES log_source (id),
    external_event_id varchar(128),
    event_time timestamptz NOT NULL,
    ingested_at timestamptz NOT NULL DEFAULT now(),
    source_ip inet NOT NULL,
    event_type varchar(32) NOT NULL,
    UNIQUE (source_id, external_event_id),
    CHECK (masklen(source_ip) = CASE family(source_ip) WHEN 4 THEN 32 ELSE 128 END)
);

CREATE INDEX security_event_rule_lookup_idx
    ON security_event (source_id, event_type, source_ip, event_time, id);

CREATE TABLE security_alert (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id uuid NOT NULL REFERENCES log_source (id),
    source_ip inet NOT NULL,
    rule_code varchar(32) NOT NULL,
    window_start timestamptz NOT NULL,
    hit_count bigint NOT NULL CHECK (hit_count > 0),
    UNIQUE (source_id, source_ip, rule_code, window_start)
);

CREATE INDEX security_alert_time_idx ON security_alert (window_start DESC, id DESC);
