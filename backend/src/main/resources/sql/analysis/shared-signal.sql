-- Reuse a current automatic analysis, never mutate its frozen evidence or its member list.
WITH origin AS (
    SELECT * FROM security_alert WHERE id=:alert
), peers AS (
    SELECT l.alert_id AS id FROM origin o JOIN anomaly_link l ON l.result_id=o.statistical_result
    UNION
    SELECT a.id FROM origin o JOIN anomaly_link l ON l.alert_id=o.id
    JOIN security_alert a ON a.statistical_result=l.result_id
    UNION
    SELECT a.id FROM origin o JOIN security_alert a
        ON a.source_id=o.source_id AND a.window_start=o.window_start
        AND o.rule_code IN ('ANO-HTTP-001','ANO-HTTP-002') AND a.rule_code IN ('ANO-HTTP-001','ANO-HTTP-002')
        AND a.id<>o.id
)
SELECT job.id FROM peers p JOIN security_alert a ON a.id=p.id
JOIN analysis_member m ON m.alert_id=a.id AND m.hit_count=a.hit_count
JOIN alert_analysis job ON job.id=m.analysis_id
WHERE job.policy_version=:version AND job.trigger_kind='AUTO'
  AND job.model_version=:model AND job.prompt_version=:prompt
  AND job.status IN ('PENDING','RUNNING','SUCCEEDED')
ORDER BY job.created_at DESC,job.id DESC LIMIT 1
