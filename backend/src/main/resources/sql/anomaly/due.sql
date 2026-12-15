-- The caller holds the source state lock. Only newly classified COUNTED events can revise a closed window.
WITH touched AS (
    SELECT DISTINCT date_bin(interval '5 minutes',event_time,timestamptz '2000-01-01Z') AS start
    FROM security_event WHERE batch_id=? AND detection_status='COUNTED'
)
SELECT c.window_start,c.coverage,coalesce(last.revision,0)+1
FROM anomaly_coverage c
LEFT JOIN LATERAL (
    SELECT revision FROM anomaly_window w
    WHERE w.source_id=c.source_id AND w.policy_version=? AND w.window_start=c.window_start
    ORDER BY revision DESC LIMIT 1
) last ON true
WHERE c.source_id=? AND c.window_start<=least(?::timestamptz,statement_timestamp())-interval '5 minutes'
  AND (last.revision IS NULL OR (c.coverage='COMPLETE' AND c.window_start IN (SELECT start FROM touched)))
  AND (?::timestamptz IS NULL OR c.window_start>?)
ORDER BY c.window_start
LIMIT ?
