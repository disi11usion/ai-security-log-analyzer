UPDATE detection_task SET status='SUCCEEDED',completed_at=clock_timestamp(),
    alerts_updated=?,counted=?,too_late=?,future_events=?,lease_id=NULL,lease_until=NULL
WHERE id=? AND status='RUNNING' AND lease_id=? AND lease_until>clock_timestamp()
