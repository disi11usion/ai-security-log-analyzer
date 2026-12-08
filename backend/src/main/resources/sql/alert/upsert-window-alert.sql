INSERT INTO security_alert (source_id, source_ip, rule_code, window_start, hit_count)
SELECT :sourceId, CAST(:sourceIp AS inet), :ruleCode, :windowStart, count(*)
