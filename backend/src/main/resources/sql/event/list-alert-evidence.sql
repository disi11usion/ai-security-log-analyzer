SELECT event.id, event.external_event_id, event.event_time
FROM security_event AS event
JOIN log_source AS source ON source.id = event.source_id
WHERE source.source_key = :sourceKey AND event.source_ip = CAST(:sourceIp AS inet)
  AND event.event_type = :eventType
  AND event.event_time >= :windowStart AND event.event_time < :windowEnd
ORDER BY event.event_time, event.id
LIMIT 100
