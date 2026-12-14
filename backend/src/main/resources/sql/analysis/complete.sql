UPDATE alert_analysis
SET status = :status, reason_code = :reason, analysis_result = CAST(:result AS jsonb),
    completed_at = clock_timestamp(), lease_id = NULL, lease_until = NULL
WHERE id = (SELECT locked.id FROM alert_analysis locked WHERE locked.id=:id FOR UPDATE)
  AND status = 'RUNNING' AND lease_id = :lease
  AND lease_until > clock_timestamp() AND attempt_deadline > clock_timestamp()
