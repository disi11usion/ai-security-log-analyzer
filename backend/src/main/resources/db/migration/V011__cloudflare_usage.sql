-- Inactive until explicitly built, evaluated and published. No fixture data is copied.
INSERT INTO embedding_space(provider, model, model_revision, dimensions, metric, preprocessor)
VALUES ('cloudflare','@cf/baai/bge-m3','unpinned',1024,'COSINE','synthetic-raw-v1');

CREATE TABLE cloudflare_usage (
    attempt_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    approval_id uuid NOT NULL,
    scenario text NOT NULL CHECK (scenario IN ('BATCH','LOOKUP','PING','ANALYSIS')),
    UNIQUE (approval_id, scenario),
    provider text NOT NULL DEFAULT 'cloudflare' CHECK (provider='cloudflare'),
    model text NOT NULL,
    model_revision text NOT NULL DEFAULT 'unpinned',
    prompt_version text,
    purpose text NOT NULL CHECK (purpose IN ('INDEX','QUERY','CHAT')),
    tariff_version text NOT NULL,
    estimated_input_tokens integer NOT NULL CHECK (estimated_input_tokens > 0),
    max_billable_output_tokens integer NOT NULL CHECK (max_billable_output_tokens >= 0),
    actual_input_tokens bigint CHECK (actual_input_tokens >= 0),
    actual_output_tokens bigint CHECK (actual_output_tokens >= 0),
    reasoning_tokens bigint CHECK (reasoning_tokens >= 0),
    reserved_neurons numeric NOT NULL CHECK (reserved_neurons > 0),
    estimated_actual_neurons numeric CHECK (estimated_actual_neurons >= 0),
    confirmed_neurons numeric CHECK (confirmed_neurons >= 0 AND confirmed_neurons < 'Infinity'::numeric),
    estimated_usd numeric NOT NULL CHECK (estimated_usd >= 0),
    state text NOT NULL DEFAULT 'RESERVED' CHECK (state IN ('RESERVED','SENDING','SETTLED','UNKNOWN','RELEASED')),
    outcome text,
    business_outcome text CHECK (business_outcome IN ('VALID','INVALID')),
    requires_review boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    completed_at timestamptz,
    CHECK ((state IN ('SETTLED','UNKNOWN','RELEASED')) = (completed_at IS NOT NULL)),
    CHECK (state <> 'SETTLED' OR (actual_input_tokens IS NOT NULL AND actual_output_tokens IS NOT NULL
            AND estimated_actual_neurons IS NOT NULL))
);
CREATE INDEX cloudflare_period ON cloudflare_usage(created_at);
-- Append-only by convention. Only an operator with provider evidence may reconcile a hold.
CREATE TABLE cloudflare_reconciliation (
    attempt_id uuid PRIMARY KEY REFERENCES cloudflare_usage(attempt_id),
    confirmed_neurons numeric NOT NULL CHECK (confirmed_neurons >= 0 AND confirmed_neurons < 'Infinity'::numeric),
    evidence_id uuid NOT NULL UNIQUE,
    reviewed_at timestamptz NOT NULL DEFAULT now(),
    reviewed_by text NOT NULL DEFAULT current_user
);

-- Require the same lock as the application and never reconcile a live network attempt.
CREATE FUNCTION review_cloudflare_usage() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM pg_advisory_xact_lock(1002004);
    IF NOT EXISTS (
        SELECT FROM cloudflare_usage WHERE attempt_id=NEW.attempt_id
          AND (state IN ('SETTLED','UNKNOWN') OR
               (state IN ('RESERVED','SENDING') AND created_at < statement_timestamp()-interval '45 seconds'))
    ) THEN
        RAISE EXCEPTION 'Attempt not eligible for review';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER check_cloudflare_review BEFORE INSERT ON cloudflare_reconciliation
    FOR EACH ROW EXECUTE FUNCTION review_cloudflare_usage();
