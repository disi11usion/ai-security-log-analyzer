SELECT id FROM detection_task WHERE id=? AND source_id=? AND batch_id=? AND batch_seq=? AND status='RUNNING'
  AND rule_snapshot_version=? AND attempt_count=? AND lease_id=? AND lease_until>clock_timestamp() FOR UPDATE
