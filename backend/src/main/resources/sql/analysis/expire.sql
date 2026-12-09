UPDATE alert_analysis
SET status = 'FAILED', reason_code = 'LEASE_EXHAUSTED', completed_at = now(), lease_id = NULL, lease_until = NULL
WHERE status = 'RUNNING' AND attempt = 3 AND lease_until <= now()
