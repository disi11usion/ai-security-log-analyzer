FROM anomaly_evidence ref JOIN security_event e ON e.id=ref.event_id
WHERE ref.window_id=:windowId AND e.source_id=:sourceId AND e.event_type=:eventType
  AND e.event_time>=:windowStart AND e.event_time<:windowEnd
