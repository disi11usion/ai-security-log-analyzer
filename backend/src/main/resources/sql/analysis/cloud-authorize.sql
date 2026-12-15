SELECT u.id FROM alert_analysis j
JOIN security_alert a ON a.id=j.alert_id JOIN log_source s ON s.id=a.source_id
LEFT JOIN analysis_policy_revision r ON r.version=j.policy_version
JOIN app_user u ON u.id=coalesce(j.requested_by,r.changed_by)
WHERE j.id=:job AND j.lease_id=:lease AND j.status='RUNNING' AND j.attempt=1
  AND j.lease_until>clock_timestamp() AND j.attempt_deadline>clock_timestamp()
  AND j.model_version=:model AND j.prompt_version=:prompt AND s.source_key IN (:sources)
  AND (j.trigger_kind='MANUAL' OR (r.enabled AND r.provider=:provider
       AND EXISTS (SELECT FROM analysis_policy WHERE id=1 AND version=r.version)))
  AND u.enabled AND u.auth_version=coalesce(j.authorization_version,r.owner_version)
  AND EXISTS (SELECT FROM app_user_role ar JOIN app_role role ON role.id=ar.role_id
              WHERE ar.user_id=u.id AND role.code='ADMIN')
FOR SHARE OF u,j
