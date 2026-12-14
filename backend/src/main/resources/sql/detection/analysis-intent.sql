INSERT INTO analysis_intent(batch_id,alert_id,previous_hits,hits,policy_version,state,reason)
SELECT ?,?,?,?,p.version,CASE WHEN r.enabled THEN 'PENDING' ELSE 'SKIPPED' END,
       CASE WHEN NOT r.enabled THEN 'POLICY_DISABLED' END
FROM analysis_policy p JOIN analysis_policy_revision r USING(version) WHERE p.id=1
