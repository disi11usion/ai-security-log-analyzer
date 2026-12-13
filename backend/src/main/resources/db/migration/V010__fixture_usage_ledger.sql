-- Local HTTP fixtures only. A unit is one payload byte, never a currency amount.
CREATE TABLE fixture_usage (
    attempt_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    purpose text NOT NULL CHECK (purpose IN ('CHAT','INDEX','QUERY')),
    model text NOT NULL,
    tariff text NOT NULL DEFAULT 'fixture-bytes-v1',
    state text NOT NULL DEFAULT 'RESERVED' CHECK (state IN ('RESERVED','SENDING','SETTLED','UNKNOWN','RELEASED')),
    reserved integer NOT NULL CHECK (reserved > 0),
    actual integer CHECK (actual BETWEEN 0 AND reserved),
    outcome text,
    CHECK ((state IN ('SETTLED','RELEASED')) = (actual IS NOT NULL)),
    CHECK (state <> 'RELEASED' OR actual = 0)
);
CREATE INDEX fixture_usage_period ON fixture_usage(created_at);
