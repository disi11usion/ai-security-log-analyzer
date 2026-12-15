package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.anomaly.CountWindow.Counts;
import com.aisecurityloganalyzer.anomaly.CountWindow.Coverage;
import com.aisecurityloganalyzer.anomaly.CountWindow.Metric;
import com.aisecurityloganalyzer.common.SqlLoader;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.aisecurityloganalyzer.anomaly.BaselinePolicy.DEFAULT;

/** Runs under the detection source lock, after classification and before batch completion. */
@Component
public class AnomalyDetector {
    private static final int PAGE_SIZE = 64;
    private final JdbcTemplate db;
    private final SqlLoader sql;

    public AnomalyDetector(JdbcTemplate db, SqlLoader sql) {
        this.db = db;
        this.sql = sql;
    }

    private String query(String name) { return sql.load("anomaly/" + name + ".sql"); }

    private record Due(OffsetDateTime start, Coverage coverage, int revision) {}
    private record History(long id, CountWindow window) {}
    public record Change(UUID alert, Long previous, long hits) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Change> detect(UUID source, UUID batch, OffsetDateTime watermark, Runnable checkpoint) {
        if (watermark == null) return List.of();
        long begin = System.nanoTime();
        var changes = new ArrayList<Change>();
        OffsetDateTime after = null;
        int processed = 0;
        while (true) {
            var due = db.query(query("due"), (r,i) -> new Due(r.getObject(1,OffsetDateTime.class),
                    Coverage.valueOf(r.getString(2)),r.getInt(3)),batch,DEFAULT.version(),source,watermark,
                    after,after,PAGE_SIZE);
            for (var slot : due) {
                if (processed % 16 == 0) checkpoint.run();
                evaluate(source, batch, watermark, slot, changes);
                processed++;
            }
            if (due.size() < PAGE_SIZE) break;
            after = due.getLast().start();
        }
        if (processed > 0) {
            LoggerFactory.getLogger(AnomalyDetector.class).info("ANOMALY_EVALUATED windows={} changes={} elapsedMs={}",
                    processed, changes.size(), (System.nanoTime()-begin)/1_000_000);
        }
        return changes;
    }

    private void evaluate(UUID source, UUID batch, OffsetDateTime watermark, Due slot, List<Change> changes) {
        var asOf = db.queryForObject("SELECT clock_timestamp()", OffsetDateTime.class);
        var current = observe(source, slot, asOf);
        var history = history(source, slot.start(), asOf);
        long window = save(current, batch, watermark, history);
        var input = new ArrayList<CountWindow>(history.size()+1);
        history.forEach(h -> input.add(h.window()));
        input.add(current);
        for (var metric : Metric.values()) {
            var result = ZScore.evaluate(source, metric, DEFAULT, current.start(), current.availableAt(), input);
            UUID id = db.queryForObject("""
                    INSERT INTO anomaly_result(window_id,metric,observed,samples,mean,deviation,delta,score,outcome)
                    VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
                    """, UUID.class,window,metric.name(),current.counts()==null ? null : current.counts().value(metric),
                    result.samples(),result.mean(),result.sampleDeviation(),result.delta(),result.score(),result.outcome().name());
            if (result.outcome() == ZScore.Outcome.ANOMALY) {
                String code = switch (metric) {
                    case SSH_FAILURES -> "ANO-SSH-001";
                    case HTTP_REQUESTS -> "ANO-HTTP-001";
                    case HTTP_4XX -> "ANO-HTTP-002";
                };
                changes.addAll(db.query(query("alert"), (r,i) -> new Change(r.getObject(1,UUID.class),
                        r.getObject(2,Long.class), r.getLong(3)), source, slot.start(), code,
                        current.counts().value(metric), id));
                db.update(query("link"), id);
            }
        }
    }

    private CountWindow observe(UUID source, Due slot, OffsetDateTime asOf) {
        if (slot.coverage()!=Coverage.COMPLETE) {
            return new CountWindow(source,DEFAULT,slot.start().toInstant(),slot.revision(),asOf.toInstant(),
                    slot.coverage(),null);
        }
        return db.queryForObject(query("counts"), (r,i) -> new CountWindow(source,DEFAULT,
                slot.start().toInstant(),slot.revision(),asOf.toInstant(),
                r.getLong(1)==0 ? Coverage.COMPLETE_ZERO : Coverage.COMPLETE,
                new Counts(r.getLong(2),r.getLong(3),r.getLong(4))),
                source, slot.start(), slot.start().plusMinutes(DEFAULT.windowMinutes()));
    }

    private List<History> history(UUID source, OffsetDateTime start, OffsetDateTime asOf) {
        return db.query(query("history"), (r,i) -> new History(r.getLong(1),new CountWindow(source,DEFAULT,
                r.getTimestamp(2).toInstant(),r.getInt(3),r.getTimestamp(4).toInstant(),Coverage.valueOf(r.getString(5)),
                r.getObject(6)==null ? null : new Counts(r.getLong(6),r.getLong(7),r.getLong(8)))),
                source,DEFAULT.version(),start.minusDays(DEFAULT.lookbackDays()),start,asOf);
    }

    private long save(CountWindow w, UUID batch, OffsetDateTime watermark, List<History> history) {
        var c = w.counts();
        var start = java.sql.Timestamp.from(w.start());
        var ids = history.stream().filter(h -> h.window().counts()!=null)
                .map(h -> Long.toString(h.id())).collect(Collectors.joining(",","{","}"));
        long id = db.queryForObject(query("save"),Long.class,w.source(),start,batch,w.revision(),
                java.sql.Timestamp.from(w.availableAt()),watermark,w.coverage().name(),
                c==null ? null : c.sshFailures(), c==null ? null : c.httpRequests(), c==null ? null : c.http4xx(),
                DEFAULT.version(),DEFAULT.windowMinutes(),DEFAULT.lookbackDays(),DEFAULT.minSamples(),
                DEFAULT.deviationTolerance(),DEFAULT.threshold(),ZScore.ALGORITHM,ids);
        if (c!=null) db.update("""
                INSERT INTO anomaly_evidence(window_id,event_id)
                SELECT ?,id FROM security_event WHERE source_id=? AND event_time>=? AND event_time<?
                    AND detection_status='COUNTED' AND event_type IN ('AUTH_FAILURE','HTTP_REQUEST')
                """, id,w.source(),start,java.sql.Timestamp.from(DEFAULT.end(w.start())));
        return id;
    }
}
