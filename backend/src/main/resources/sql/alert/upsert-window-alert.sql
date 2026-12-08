INSERT INTO security_alert (source_id, source_ip, rule_code, window_start, hit_count)
SELECT :sourceId, CAST(:sourceIp AS inet), :ruleCode, :windowStart, count(*)
FROM security_event
WHERE source_id = :sourceId AND source_ip = CAST(:sourceIp AS inet) AND event_type = :eventType
  AND event_time >= :windowStart AND event_time < :windowEnd
HAVING count(*) >= :threshold
ON CONFLICT (source_id, source_ip, rule_code, window_start)
DO UPDATE SET hit_count = EXCLUDED.hit_count
