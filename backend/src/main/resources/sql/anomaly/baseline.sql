SELECT h.id AS window_id,h.window_start,h.revision,
       CASE :metric WHEN 'SSH_FAILURES' THEN h.ssh WHEN 'HTTP_REQUESTS' THEN h.requests ELSE h.errors END AS observed
FROM anomaly_window w CROSS JOIN LATERAL unnest(w.history_ids) AS used(id)
JOIN anomaly_window h ON h.id=used.id AND h.source_id=w.source_id
WHERE w.id=:window ORDER BY h.window_start
