SELECT alert.id, source.source_key, host(alert.source_ip) AS source_ip,
       alert.rule_code, alert.window_start, alert.hit_count,
       r.id AS result_id,r.window_id,w.revision,r.metric,r.samples,r.mean,r.deviation,r.score,
       w.threshold,w.algorithm,w.policy_version
FROM security_alert AS alert
LEFT JOIN anomaly_result r ON r.id=alert.statistical_result
LEFT JOIN anomaly_window w ON w.id=r.window_id
JOIN log_source AS source ON source.id = alert.source_id
ORDER BY alert.window_start DESC, alert.id DESC LIMIT 100
