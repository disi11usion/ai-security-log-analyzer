SELECT e.id, s.source_key, host(e.source_ip) AS source_ip, e.event_type,
       e.event_time, e.ingested_at, e.external_event_id
FROM security_event e
JOIN log_source s ON s.id = e.source_id
WHERE TRUE
