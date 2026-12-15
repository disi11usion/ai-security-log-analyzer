-- HTTP minute windows can share evidence with exactly one five-minute 4xx window.
-- A same-IP match alone is insufficient. Only use revisions signalled under this policy.
WITH origin AS (
    SELECT * FROM security_alert WHERE id=:alert
), related AS (
    SELECT a.* FROM security_alert a JOIN origin o
      ON a.source_id=o.source_id AND a.source_ip IS NOT DISTINCT FROM o.source_ip
     AND a.window_start >= date_bin(interval '5 minutes',o.window_start,timestamptz '2000-01-01Z')
     AND a.window_start < date_bin(interval '5 minutes',o.window_start,timestamptz '2000-01-01Z') + interval '5 minutes'
    WHERE a.id=o.id OR (:combine AND o.rule_code IN ('RULE-HTTP-001','RULE-HTTP-002')
          AND a.rule_code IN ('RULE-HTTP-001','RULE-HTTP-002')
          AND EXISTS (SELECT FROM analysis_intent i WHERE i.alert_id=a.id
                      AND i.policy_version=:version AND i.hits=a.hit_count))
), shared AS (
    SELECT m.id FROM related m WHERE m.rule_code='RULE-HTTP-001'
      AND EXISTS (SELECT FROM related WHERE rule_code='RULE-HTTP-002')
      AND EXISTS (SELECT FROM security_event e WHERE e.source_id=m.source_id AND e.source_ip=m.source_ip
          AND e.event_type='HTTP_REQUEST' AND e.http_status BETWEEN 400 AND 499 AND e.detection_status='COUNTED'
          AND e.event_time>=m.window_start AND e.event_time<m.window_start+interval '1 minute')
)
SELECT id,rule_code,hit_count FROM related
WHERE id=:alert OR ((rule_code='RULE-HTTP-002' OR id IN (SELECT id FROM shared))
    AND (EXISTS (SELECT FROM origin WHERE rule_code='RULE-HTTP-002') OR :alert IN (SELECT id FROM shared)))
ORDER BY (rule_code='RULE-HTTP-002') DESC, id
