SELECT DISTINCT ON (window_start) id,window_start,revision,available_at,coverage,ssh,requests,errors
FROM anomaly_window
WHERE source_id=? AND policy_version=? AND window_start>=? AND window_start<? AND available_at<=?
ORDER BY window_start,revision DESC
