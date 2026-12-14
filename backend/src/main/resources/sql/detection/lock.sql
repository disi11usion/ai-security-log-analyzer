SELECT last_completed_seq,watermark FROM source_detection_state
WHERE source_id=? AND NOT blocked FOR NO KEY UPDATE
