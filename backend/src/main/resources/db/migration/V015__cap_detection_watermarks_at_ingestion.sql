-- R-2. Drain old writers before upgrading. Keep V013's separate corruption audit intact.
CREATE TABLE detection_watermark_cap (
    source_id uuid PRIMARY KEY REFERENCES source_detection_state,
    previous_watermark timestamptz NOT NULL,
    capped_watermark timestamptz NOT NULL,
    adjusted_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (capped_watermark < previous_watermark
       AND capped_watermark >= previous_watermark - interval '5 minutes')
);

-- Rebuild per event, not from independent maxima. Exclude invalid pre-V012 history
-- even if it is still classified as COUNTED. Leave unexplained watermarks alone.
WITH bounds AS (
    SELECT source_id, max(event_time) AS previous_max,
           max(least(event_time, ingested_at)) AS capped_max
    FROM security_event
    WHERE detection_status = 'COUNTED'
      AND event_time <= ingested_at + interval '5 minutes'
    GROUP BY source_id
), adjusted AS (
    UPDATE source_detection_state s
    SET watermark = b.capped_max, updated_at = clock_timestamp()
    FROM bounds b
    WHERE s.source_id = b.source_id AND s.watermark = b.previous_max
      AND b.capped_max < s.watermark
    RETURNING s.source_id, b.previous_max, s.watermark
)
INSERT INTO detection_watermark_cap(source_id, previous_watermark, capped_watermark)
SELECT source_id, previous_max, watermark FROM adjusted;
