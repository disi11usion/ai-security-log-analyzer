SELECT r.id,w.id AS window_id,s.source_key,w.window_start,w.revision,w.available_at,w.watermark,w.coverage,
       w.algorithm,w.policy_version,w.window_minutes,w.lookback_days,w.minimum_samples,w.tolerance,w.threshold,
       r.metric,r.observed,r.samples,r.mean,r.deviation,r.delta,r.score,r.outcome
FROM anomaly_result r JOIN anomaly_window w ON w.id=r.window_id JOIN log_source s ON s.id=w.source_id
