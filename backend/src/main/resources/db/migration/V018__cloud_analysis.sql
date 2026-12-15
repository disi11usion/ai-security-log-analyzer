ALTER TABLE analysis_policy_revision
    ADD COLUMN provider text NOT NULL DEFAULT 'MOCK' CHECK (provider IN ('MOCK','CLOUDFLARE','CLOUDFLARE_RAG')),
    ADD COLUMN owner_version bigint,
    ADD CHECK (provider='MOCK' OR (changed_by IS NOT NULL AND owner_version IS NOT NULL));

-- A reservation survives a timeout, crash or lease change. No resend for the same purpose.
CREATE TABLE analysis_cloud_call (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    analysis_id uuid NOT NULL REFERENCES alert_analysis,
    purpose text NOT NULL CHECK (purpose IN ('CHAT','RERANK')),
    model text NOT NULL,
    tariff text NOT NULL,
    reserved_neurons numeric(12,6) NOT NULL CHECK (reserved_neurons > 0),
    reserved_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    state text NOT NULL DEFAULT 'RESERVED' CHECK (state IN ('RESERVED','SENDING','SETTLED','UNKNOWN','EXHAUSTED','OVER_LIMIT')),
    input_tokens bigint CHECK (input_tokens >= 0),
    output_tokens bigint CHECK (output_tokens >= 0),
    UNIQUE(analysis_id,purpose)
);
CREATE INDEX analysis_cloud_day ON analysis_cloud_call(reserved_at, analysis_id);
