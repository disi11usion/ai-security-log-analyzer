package com.aisecurityloganalyzer.demo.application;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.demo.repository.LogSourceRepository;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import com.aisecurityloganalyzer.log.repository.SecurityEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class DemoIngestionService {

    private final LogSourceRepository sources;
    private final SecurityEventRepository events;
    private final JdbcTemplate db;
    private final SqlLoader sql;

    DemoIngestionService(LogSourceRepository sources, SecurityEventRepository events, JdbcTemplate db, SqlLoader sql) {
        this.sources = sources;
        this.events = events;
        this.db = db;
        this.sql = sql;
    }

    public record Receipt(UUID batchId, int received, int accepted, int rejected, int duplicate,
                          String detectionStatus, String errorCode, OffsetDateTime completedAt,
                          Integer alertsUpdated, Integer counted, Integer tooLate, Integer futureEvents, boolean canRetry) {
        public Receipt {
            if (received < 1 || accepted < 0 || rejected < 0 || duplicate < 0
                    || received != accepted + rejected + duplicate) throw new IllegalArgumentException();
        }
    }

    @Transactional
    public Receipt importEvents(AccountPrincipal actor, String sourceKey, ImportRequest request,
                                int received, List<SecurityEvent> batch) {
        authorize(actor, false);
        UUID source = sources.ensureAndLock(sourceKey);
        if (request.key() != null) {
            var existing = db.query("""
                    SELECT id,request_digest FROM ingest_batch
                    WHERE actor_id=? AND route=? AND source_id=? AND idempotency_key=?
                    """, (r,i) -> {
                if (!request.digest().equals(r.getString(2))) throw new ResponseStatusException(HttpStatus.CONFLICT);
                return r.getObject(1, UUID.class);
            }, actor.id(), request.route(), source, request.key());
            if (!existing.isEmpty()) return read(actor, existing.getFirst());
        }
        long seq = db.queryForObject(sql.load("detection/allocate.sql"), Long.class, source);
        UUID id = db.queryForObject(sql.load("detection/receive.sql"), UUID.class, source, seq, actor.id(),
                request.route(), request.key(), request.digest(), received, batch.size(), received - batch.size());
        int accepted = 0;
        for (var event : batch) {
            if (events.insert(source, id, event)) accepted++;
        }
        db.update("UPDATE ingest_batch SET accepted_count=?,duplicate_count=? WHERE id=?",
                accepted, batch.size()-accepted, id);
        db.update("INSERT INTO detection_task(batch_id,source_id,batch_seq,rule_snapshot_version) VALUES (?,?,?,?)",
                id, source, seq, DetectionRule.VERSION);
        return read(actor, id);
    }

    @Transactional
    public Receipt status(AccountPrincipal actor, UUID id) {
        authorize(actor, false);
        return read(actor, id);
    }

    private Receipt read(AccountPrincipal actor, UUID id) {
        boolean admin = actor.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return db.query(sql.load("detection/status.sql"), (r,i) -> new Receipt(id, r.getInt(2), r.getInt(3),
                r.getInt(4), r.getInt(5), r.getString(6), r.getString(7), r.getObject(8, OffsetDateTime.class),
                r.getObject(9, Integer.class), r.getObject(10, Integer.class), r.getObject(11, Integer.class),
                r.getObject(12, Integer.class), admin && "FAILED".equals(r.getString(6))), id, actor.id(), admin)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void authorize(AccountPrincipal actor, boolean admin) {
        if (db.queryForList(sql.load("detection/authorize.sql"), UUID.class, actor.id(), actor.version(), admin).isEmpty())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Transactional
    public Receipt retry(AccountPrincipal actor, UUID id) {
        authorize(actor, true);
        UUID source = db.queryForList("SELECT source_id FROM ingest_batch WHERE id=?", UUID.class, id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        long head = db.queryForObject("SELECT last_completed_seq+1 FROM source_detection_state WHERE source_id=? FOR UPDATE",
                Long.class, source);
        if (db.update(sql.load("detection/retry.sql"), id, head, actor.id()) != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        db.update("UPDATE source_detection_state SET blocked=false,updated_at=clock_timestamp() WHERE source_id=?", source);
        return read(actor, id);
    }
}
