SELECT i.id,i.alert_id,i.hits,i.policy_version,a.rule_code,a.hit_count, i.failures,
       extract(epoch FROM clock_timestamp()-i.available_at)*1000 AS wait_ms
FROM analysis_intent i JOIN security_alert a ON a.id=i.alert_id
CROSS JOIN analysis_policy p
WHERE i.state='PENDING' AND (i.available_at<=statement_timestamp() OR i.policy_version<>p.version)
ORDER BY i.available_at,i.id LIMIT 1 FOR UPDATE OF p,i SKIP LOCKED
