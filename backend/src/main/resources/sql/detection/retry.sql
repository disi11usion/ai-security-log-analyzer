WITH failed AS (
    SELECT id,error_code FROM detection_task WHERE batch_id=? AND batch_seq=? AND status='FAILED' FOR UPDATE
), audit AS (
    INSERT INTO detection_retry_audit(task_id,error_code,actor_id)
    SELECT id,error_code,? FROM failed RETURNING task_id
)
UPDATE detection_task SET status='PENDING',attempt_count=0,shutdown_refunded=false,contention_refunded=false,error_code=NULL,started_at=NULL,
    completed_at=NULL,available_at=clock_timestamp() WHERE id IN (SELECT task_id FROM audit)
