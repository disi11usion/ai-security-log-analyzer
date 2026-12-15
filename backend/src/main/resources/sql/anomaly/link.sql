-- Link only alerts with actual shared COUNTED evidence, including one-minute HTTP request rules.
INSERT INTO anomaly_link(result_id,alert_id)
SELECT DISTINCT r.id,a.id FROM anomaly_result r
JOIN anomaly_window w ON w.id=r.window_id
JOIN anomaly_evidence ref ON ref.window_id=w.id
JOIN security_event e ON e.id=ref.event_id
JOIN security_alert a ON a.source_id=w.source_id AND a.source_ip=e.source_ip
 AND a.window_start=date_bin(CASE a.rule_code WHEN 'RULE-HTTP-001' THEN interval '1 minute'
                                              ELSE interval '5 minutes' END,e.event_time,timestamptz '2000-01-01Z')
WHERE r.id=? AND (
    (r.metric='SSH_FAILURES' AND e.event_type='AUTH_FAILURE' AND a.rule_code='RULE-SSH-001')
 OR (r.metric IN ('HTTP_REQUESTS','HTTP_4XX') AND e.event_type='HTTP_REQUEST'
     AND (r.metric='HTTP_REQUESTS' OR e.http_status BETWEEN 400 AND 499)
     AND (a.rule_code='RULE-HTTP-001' OR (a.rule_code='RULE-HTTP-002' AND e.http_status BETWEEN 400 AND 499))))
