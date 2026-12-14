package com.aisecurityloganalyzer.detection.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DetectionTaskRepository {
    public record Lease(UUID task, UUID source, UUID batch, UUID token, int attempt, String version, long waitMs) {}
    public record State(long completed, OffsetDateTime watermark) {}
    public record Event(UUID id, OffsetDateTime time, OffsetDateTime received, String ip,
                        SecurityEvent.Type type, Integer status) {}

    private final JdbcTemplate db;
    private final SqlLoader sql;

    public DetectionTaskRepository(JdbcTemplate db, SqlLoader sql) {
        this.db = db;
        this.sql = sql;
    }

    private String query(String name) { return sql.load("detection/" + name + ".sql"); }

    public void limits() { db.execute(query("limits")); }

    public Optional<Lease> lockHead() {
        return db.query(query("head"), (r,i) -> new Lease(r.getObject(1, UUID.class),
                r.getObject(2, UUID.class), r.getObject(3, UUID.class), UUID.randomUUID(),
                r.getInt(4)+1, r.getString(5), r.getLong(6))).stream().findFirst();
    }

    public int expire(Lease job) { return db.update(query("expire"),job.task()); }
    public int claim(Lease job) { return db.update(query("claim"),job.token(),job.task()); }
    public int renew(Lease job) { return db.update(query("renew"),job.task(),job.token()); }

    public Optional<State> lockState(UUID source) {
        return db.query(query("lock"), (r,i) -> new State(r.getLong(1),r.getObject(2,OffsetDateTime.class)),
                source).stream().findFirst();
    }

    public int guard(Lease job, long head) {
        return db.queryForList(query("guard"), UUID.class, job.task(), job.source(), job.batch(),
                head, job.version(), job.attempt(), job.token()).size();
    }

    public List<Event> events(Lease job) {
        return db.query(query("events"), (r,i) -> new Event(r.getObject(1, UUID.class),
                r.getObject(2, OffsetDateTime.class), r.getObject(3, OffsetDateTime.class), r.getString(4),
                SecurityEvent.Type.valueOf(r.getString(5)), r.getObject(6, Integer.class)), job.batch(), job.source());
    }

    public int accepted(UUID batch) {
        return db.queryForObject("SELECT accepted_count FROM ingest_batch WHERE id=?", Integer.class,batch);
    }

    public int[] classify(List<Object[]> changes) {
        return db.batchUpdate("UPDATE security_event SET detection_status=? WHERE id=? AND detection_status='PENDING'", changes);
    }

    public int advance(UUID source, State state, OffsetDateTime next) {
        return db.update("""
                UPDATE source_detection_state SET last_completed_seq=last_completed_seq+1,
                watermark=?,updated_at=clock_timestamp() WHERE source_id=? AND last_completed_seq=? AND NOT blocked
                """, next, source, state.completed());
    }

    public int recordIntent(UUID batch, DetectionRepository.AlertChange change) {
        return db.update(query("analysis-intent"),batch,change.id(),change.previousCount(),change.currentCount());
    }

    public int complete(Lease job, int updated, int counted, int late, int future) {
        return db.update(query("complete"), updated, counted, late, future, job.task(), job.token());
    }

    // Read without locking to choose a path. Both writes fence the token again under lock.
    public boolean refunded(Lease job, boolean shutdown) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT CASE WHEN ? THEN shutdown_refunded ELSE contention_refunded END
                FROM detection_task WHERE id=?
                """, Boolean.class, shutdown, job.task()));
    }

    public int release(Lease job, String reason, boolean shutdown) {
        return JdbcClient.create(db).sql(query("release")).param("reason",reason)
                .param("shutdown",shutdown).param("id",job.task())
                .param("lease",job.token()).param("attempt",job.attempt()).update();
    }

    public int fail(Lease job, String status, String reason, int delay) {
        return db.update(query("fail"),status,reason,delay,job.task(),job.token());
    }

    public int block(UUID source) {
        return db.update("UPDATE source_detection_state SET blocked=true,updated_at=clock_timestamp() WHERE source_id=?",source);
    }
}
