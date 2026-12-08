INSERT INTO security_event (source_id, external_event_id, event_time, source_ip, event_type)
VALUES (:sourceId, :externalId, :eventTime, CAST(:sourceIp AS inet), :eventType)
ON CONFLICT (source_id, external_event_id) DO NOTHING
RETURNING host(source_ip) AS source_ip,
          date_bin(make_interval(mins => :minutes), event_time, TIMESTAMPTZ 'epoch') AS window_start
