INSERT INTO alert_analysis
    (alert_id, requested_by, authorization_version, request_key, evidence_snapshot, evidence_fingerprint,
     model_version, prompt_version)
VALUES
    (:alert, :actor, :authVersion, :request, CAST(:snapshot AS jsonb), :fingerprint, :model, :prompt)
ON CONFLICT (alert_id, requested_by, request_key) DO NOTHING
RETURNING id
