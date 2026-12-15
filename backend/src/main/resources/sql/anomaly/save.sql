INSERT INTO anomaly_window(source_id,window_start,batch_id,revision,available_at,watermark,coverage,
    ssh,requests,errors,policy_version,window_minutes,lookback_days,minimum_samples,tolerance,threshold,algorithm,history_ids)
VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::bigint[]) RETURNING id
