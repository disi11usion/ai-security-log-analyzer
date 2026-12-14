UPDATE alert_analysis
SET status='FAILED', reason_code='LEASE_EXHAUSTED', completed_at=clock_timestamp(), lease_id=NULL, lease_until=NULL
WHERE id IN (SELECT id FROM alert_analysis WHERE status='RUNNING' AND attempt=3
             AND lease_until<=clock_timestamp() LIMIT 32 FOR UPDATE SKIP LOCKED)
