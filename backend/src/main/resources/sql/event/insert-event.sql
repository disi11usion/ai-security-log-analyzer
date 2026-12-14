INSERT INTO security_event (batch_id, source_id, external_event_id, event_time, source_ip, event_type,
                            http_method, request_path, http_status)
VALUES (:batchId, :sourceId, :externalId, :eventTime, CAST(:sourceIp AS inet), :eventType,
        :httpMethod, :requestPath, :httpStatus)
ON CONFLICT (source_id, external_event_id) DO NOTHING
