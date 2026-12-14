INSERT INTO ingest_batch(source_id,batch_seq,actor_id,route,idempotency_key,request_digest,
                         received_count,accepted_count,rejected_count,duplicate_count)
VALUES (?,?,?,?,?,?,?,?,?,0) RETURNING id
