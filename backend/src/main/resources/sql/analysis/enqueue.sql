INSERT INTO alert_analysis
    (alert_id, requested_by, authorization_version, request_key, evidence_snapshot, evidence_fingerprint,
     model_version, prompt_version, parent_id)
VALUES
    (:alert, :actor, :authVersion, :request, CAST(:snapshot AS jsonb), :fingerprint, :model, :prompt, :parent)
ON CONFLICT (alert_id, requested_by, request_key) DO NOTHING
RETURNING id
