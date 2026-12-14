SELECT e.id FROM anomaly_evidence x JOIN security_event e ON e.id=x.event_id
WHERE x.window_id=:window AND (
    (:metric='SSH_FAILURES' AND e.event_type='AUTH_FAILURE') OR
    (:metric='HTTP_REQUESTS' AND e.event_type='HTTP_REQUEST') OR
    (:metric='HTTP_4XX' AND e.event_type='HTTP_REQUEST' AND e.http_status BETWEEN 400 AND 499))
ORDER BY e.event_time,e.id LIMIT :size OFFSET :offset
