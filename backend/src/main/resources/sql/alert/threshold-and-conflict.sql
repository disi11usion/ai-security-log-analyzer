HAVING count(*) >= :threshold
ON CONFLICT (source_id, source_ip, rule_code, window_start)
DO UPDATE SET hit_count = EXCLUDED.hit_count
RETURNING id, OLD.hit_count AS previous_count, NEW.hit_count AS current_count
