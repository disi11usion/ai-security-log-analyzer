SELECT id,event_time,ingested_at,host(source_ip),event_type,http_status
FROM security_event WHERE batch_id=? AND source_id=? AND detection_status='PENDING'
