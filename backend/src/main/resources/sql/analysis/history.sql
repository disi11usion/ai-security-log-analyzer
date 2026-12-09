SELECT id, alert_id, status, reason_code, evidence_fingerprint, model_version, prompt_version, created_at, completed_at
FROM alert_analysis WHERE alert_id = :alert ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset
