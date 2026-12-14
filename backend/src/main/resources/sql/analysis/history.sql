SELECT a.id,a.alert_id,a.status,a.reason_code,a.evidence_fingerprint,a.model_version,a.prompt_version,
       a.created_at,a.completed_at,a.trigger_kind,a.policy_version,a.parent_id,a.group_id,
       (SELECT count(*) FROM analysis_member m WHERE m.analysis_id=a.id) AS member_count
FROM alert_analysis a
WHERE a.alert_id=:alert OR EXISTS (SELECT FROM analysis_member m WHERE m.analysis_id=a.id AND m.alert_id=:alert)
  OR EXISTS (SELECT FROM analysis_intent i WHERE i.analysis_id=a.id AND i.alert_id=:alert)
ORDER BY a.created_at DESC,a.id DESC LIMIT :limit OFFSET :offset
