UPDATE detection_task SET status=?,error_code=?,lease_id=NULL,lease_until=NULL,
    available_at=clock_timestamp()+? * interval '1 second',
    completed_at=CASE WHEN attempt_count=3 THEN clock_timestamp() END
WHERE id=? AND status='RUNNING' AND lease_id=? AND lease_until>clock_timestamp()
