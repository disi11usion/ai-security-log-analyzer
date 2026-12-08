SELECT alert.id, source.source_key, host(alert.source_ip) AS source_ip,
       alert.rule_code, alert.window_start, alert.hit_count
FROM security_alert AS alert
JOIN log_source AS source ON source.id = alert.source_id
ORDER BY alert.window_start DESC, alert.id DESC LIMIT 100
