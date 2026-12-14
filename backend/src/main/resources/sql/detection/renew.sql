UPDATE detection_task
SET lease_until=least(clock_timestamp()+interval '15 seconds',started_at+interval '60 seconds')
WHERE id=? AND status='RUNNING' AND lease_id=? AND lease_until>clock_timestamp()
  AND started_at+interval '60 seconds'>clock_timestamp()
