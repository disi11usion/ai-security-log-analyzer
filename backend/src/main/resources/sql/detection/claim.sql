UPDATE detection_task SET status='RUNNING', lease_id=?, lease_until=clock_timestamp()+interval '15 seconds',
    started_at=clock_timestamp(), attempt_count=attempt_count+1, error_code=NULL
WHERE id=? AND attempt_count<3 AND (status='PENDING' OR lease_until<=clock_timestamp())
