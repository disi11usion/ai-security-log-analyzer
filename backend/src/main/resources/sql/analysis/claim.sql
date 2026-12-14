WITH candidate AS (
    SELECT id FROM alert_analysis
    WHERE NOT EXISTS (SELECT FROM alert_analysis WHERE status='RUNNING' AND lease_until>statement_timestamp())
      AND attempt < 3 AND (status = 'PENDING' OR (status = 'RUNNING' AND lease_until <= clock_timestamp()))
    ORDER BY created_at, id FOR UPDATE SKIP LOCKED LIMIT 1
)
UPDATE alert_analysis job
SET status = 'RUNNING', lease_id = gen_random_uuid(), lease_until = clock_timestamp() + interval '30 seconds',
    attempt_deadline = clock_timestamp() + interval '120 seconds',
    attempt = attempt + 1
FROM candidate WHERE job.id = candidate.id
RETURNING job.id, job.lease_id, job.requested_by, job.authorization_version, job.evidence_snapshot,
          job.model_version, job.prompt_version, job.policy_version, job.attempt,
          extract(epoch FROM clock_timestamp()-job.created_at)*1000 AS wait_ms
