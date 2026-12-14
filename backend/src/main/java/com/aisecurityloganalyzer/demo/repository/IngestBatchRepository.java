package com.aisecurityloganalyzer.demo.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class IngestBatchRepository {
    private final JdbcTemplate db;
    private final SqlLoader sql;

    public IngestBatchRepository(JdbcTemplate db, SqlLoader sql) {
        this.db = db;
        this.sql = sql;
    }

    public record Existing(UUID id, String digest) {}
    public record Receipt(UUID batchId, int received, int accepted, int rejected, int duplicate,
                          String detectionStatus, String errorCode, OffsetDateTime completedAt,
                          Integer alertsUpdated, Integer counted, Integer tooLate, Integer futureEvents, boolean canRetry) {
        public Receipt {
            if (received < 1 || accepted < 0 || rejected < 0 || duplicate < 0
                    || received != accepted + rejected + duplicate) throw new IllegalArgumentException();
        }
    }

    public boolean authorized(UUID actor, long version, boolean admin, boolean write) {
        String path = write ? "detection/authorize.sql" : "detection/authorize-read.sql";
        return !db.queryForList(sql.load(path),UUID.class,actor,version,admin).isEmpty();
    }

    public Optional<Existing> find(UUID actor, String route, UUID source, UUID key) {
        return db.query("""
                SELECT id,request_digest FROM ingest_batch
                WHERE actor_id=? AND route=? AND source_id=? AND idempotency_key=?
                """, (r,i) -> new Existing(r.getObject(1,UUID.class),r.getString(2)),
                actor, route, source, key).stream().findFirst();
    }

    public long allocate(UUID source) {
        return db.queryForObject(sql.load("detection/allocate.sql"),Long.class,source);
    }

    public UUID receive(UUID source, long seq, UUID actor, String route, UUID key, String digest,
                        int received, int valid) {
        return db.queryForObject(sql.load("detection/receive.sql"), UUID.class, source, seq, actor,
                route,key,digest,received,valid,received-valid);
    }

    public int recordCounts(UUID id, int accepted, int duplicate) {
        return db.update("UPDATE ingest_batch SET accepted_count=?,duplicate_count=? WHERE id=?",accepted,duplicate,id);
    }

    public int enqueue(UUID id, UUID source, long seq, String version) {
        return db.update("INSERT INTO detection_task(batch_id,source_id,batch_seq,rule_snapshot_version) VALUES (?,?,?,?)",
                id,source,seq,version);
    }

    public Optional<Receipt> read(UUID actor, boolean admin, UUID id) {
        return db.query(sql.load("detection/status.sql"), (r,i) -> new Receipt(id, r.getInt("received_count"),
                r.getInt("accepted_count"),r.getInt("rejected_count"),r.getInt("duplicate_count"),
                r.getString("status"),r.getString("error_code"),r.getObject("completed_at",OffsetDateTime.class),
                r.getObject("alerts_updated",Integer.class),r.getObject("counted",Integer.class),
                r.getObject("too_late",Integer.class),r.getObject("future_events",Integer.class),
                admin && "FAILED".equals(r.getString("status"))),id,actor,admin).stream().findFirst();
    }

    public Optional<UUID> source(UUID id) {
        return db.queryForList("SELECT source_id FROM ingest_batch WHERE id=?",UUID.class,id).stream().findFirst();
    }

    public long lockHead(UUID source) {
        return db.queryForObject("SELECT last_completed_seq+1 FROM source_detection_state WHERE source_id=? FOR NO KEY UPDATE",
                Long.class,source);
    }

    public int retry(UUID id, long head, UUID actor) {
        return db.update(sql.load("detection/retry.sql"),id,head,actor);
    }

    public int unblock(UUID source) {
        return db.update("UPDATE source_detection_state SET blocked=false,updated_at=clock_timestamp() WHERE source_id=? AND blocked",source);
    }
}
