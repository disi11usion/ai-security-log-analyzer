FROM security_event e
WHERE e.source_id = :sourceId AND e.source_ip = CAST(:sourceIp AS inet) AND e.event_type = :eventType
  AND e.event_time >= :windowStart AND e.event_time < :windowEnd
  AND e.detection_status = 'COUNTED'
