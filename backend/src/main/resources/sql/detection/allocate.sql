INSERT INTO source_detection_state(source_id,last_received_seq) VALUES (?,1)
ON CONFLICT (source_id) DO UPDATE SET last_received_seq=source_detection_state.last_received_seq+1,
    updated_at=clock_timestamp()
RETURNING last_received_seq
