INSERT INTO security_alert(source_id,window_start,rule_code,hit_count,statistical_result)
VALUES (?,?,?,?,?)
ON CONFLICT (source_id,rule_code,window_start) WHERE source_ip IS NULL
DO UPDATE SET hit_count=excluded.hit_count,statistical_result=excluded.statistical_result
WHERE security_alert.hit_count<>excluded.hit_count
RETURNING id,OLD.hit_count,NEW.hit_count
