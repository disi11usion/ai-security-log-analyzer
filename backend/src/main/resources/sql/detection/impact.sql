-- V012 read-only preflight. Related alerts and snapshots are candidates for human review.
WITH affected AS (
    SELECT DISTINCT source_id FROM security_event
    WHERE batch_id IS NULL AND detection_status='COUNTED'
      AND event_time > ingested_at + interval '5 minutes'
)
SELECT s.source_id, s.watermark,
       count(*) FILTER (WHERE batch_id IS NULL AND detection_status='COUNTED'
          AND event_time > ingested_at + interval '5 minutes') AS invalid_history,
       count(*) FILTER (WHERE detection_status='FUTURE_EVENT_TIME') AS excluded_future,
       count(*) FILTER (WHERE detection_status='TOO_LATE'
          AND event_time <= ingested_at + interval '5 minutes') AS possible_false_late,
       (SELECT count(*) FROM security_alert a WHERE a.source_id=s.source_id) AS related_alerts,
       (SELECT count(*) FROM alert_analysis h JOIN security_alert a ON a.id=h.alert_id
          WHERE a.source_id=s.source_id) AS related_snapshots
FROM affected JOIN source_detection_state s USING(source_id) JOIN security_event USING(source_id)
GROUP BY s.source_id, s.watermark
