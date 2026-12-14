SELECT t.id,t.source_id,t.batch_id,t.attempt_count,t.rule_snapshot_version,
       extract(epoch FROM clock_timestamp()-t.created_at)*1000 AS wait_ms
FROM detection_task t JOIN source_detection_state s ON s.source_id=t.source_id
WHERE NOT s.blocked AND t.batch_seq=s.last_completed_seq+1
  AND ((t.status='PENDING' AND t.attempt_count<3 AND t.available_at<=statement_timestamp())
    OR (t.status='RUNNING' AND t.lease_until<=statement_timestamp()))
ORDER BY t.available_at,t.id
LIMIT 1 FOR NO KEY UPDATE OF s SKIP LOCKED FOR UPDATE OF t SKIP LOCKED
