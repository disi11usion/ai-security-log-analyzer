-- Task-only CAS after confirmed rollback. Never waits on or modifies source progress.
UPDATE detection_task
SET status='PENDING', lease_id=NULL, lease_until=NULL, attempt_count=attempt_count-1,
    available_at=clock_timestamp()+interval '3 seconds', error_code=:reason,
    shutdown_refunded=shutdown_refunded OR :shutdown,
    contention_refunded=contention_refunded OR NOT :shutdown
WHERE id=(SELECT locked.id FROM detection_task locked WHERE locked.id=:id FOR UPDATE)
  AND status='RUNNING' AND lease_id=:lease AND attempt_count=:attempt
  AND lease_until>clock_timestamp()
  AND CASE WHEN :shutdown THEN NOT shutdown_refunded ELSE NOT contention_refunded END
