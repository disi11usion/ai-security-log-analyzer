-- Run with writers drained. Preserve all historical classifications, alerts and snapshots.
CREATE TABLE detection_watermark_repair (
    source_id uuid PRIMARY KEY REFERENCES source_detection_state,
    previous_watermark timestamptz NOT NULL,
    repaired_watermark timestamptz,
    repaired_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (repaired_watermark IS NULL OR repaired_watermark < previous_watermark)
);

WITH affected AS (
    SELECT s.source_id, s.watermark
    FROM source_detection_state s
    WHERE EXISTS (
        SELECT FROM security_event e WHERE e.source_id=s.source_id AND e.batch_id IS NULL
          AND e.detection_status='COUNTED' AND e.event_time=s.watermark
          AND e.event_time > e.ingested_at + interval '5 minutes'
    )
), rebuilt AS (
    SELECT a.source_id,a.watermark,max(e.event_time) AS valid_max
    FROM affected a LEFT JOIN security_event e ON e.source_id=a.source_id
        AND e.detection_status='COUNTED' AND e.event_time <= e.ingested_at + interval '5 minutes'
    GROUP BY a.source_id,a.watermark
)
INSERT INTO detection_watermark_repair(source_id,previous_watermark,repaired_watermark)
SELECT source_id,watermark,valid_max FROM rebuilt WHERE valid_max IS NULL OR valid_max<watermark;

UPDATE source_detection_state s SET watermark=r.repaired_watermark,updated_at=clock_timestamp()
FROM detection_watermark_repair r WHERE r.source_id=s.source_id AND s.watermark=r.previous_watermark;
