SELECT b.id, received_count, accepted_count, rejected_count, duplicate_count,
       t.status, error_code, completed_at, alerts_updated, counted, too_late, future_events
FROM ingest_batch b JOIN detection_task t ON t.batch_id=b.id
WHERE b.id=? AND (b.actor_id=? OR ?)
