UPDATE alert_analysis
SET lease_until=least(clock_timestamp()+interval '30 seconds',attempt_deadline)
WHERE id=(SELECT locked.id FROM alert_analysis locked WHERE locked.id=:id FOR UPDATE)
  AND status='RUNNING' AND lease_id=:lease AND lease_until>clock_timestamp()
  AND attempt_deadline>clock_timestamp()
