UPDATE alert_analysis
SET status = :status, reason_code = :reason, analysis_result = CAST(:result AS jsonb),
    completed_at = now(), lease_id = NULL, lease_until = NULL
WHERE id = :id AND status = 'RUNNING' AND lease_id = :lease AND lease_until > now()
