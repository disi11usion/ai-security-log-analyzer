UPDATE detection_task SET status='FAILED',error_code='LEASE_EXPIRED',completed_at=clock_timestamp(),
lease_id=NULL,lease_until=NULL WHERE id=? AND lease_until<=clock_timestamp() AND attempt_count=3
