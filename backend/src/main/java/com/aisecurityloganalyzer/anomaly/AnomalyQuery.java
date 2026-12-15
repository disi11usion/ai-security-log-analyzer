package com.aisecurityloganalyzer.anomaly;

import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class AnomalyQuery {
    private final JdbcClient db;
    private final SqlLoader sql;

    AnomalyQuery(JdbcClient db, SqlLoader sql) {
        this.db = db;
        this.sql = sql;
    }

    record Result(UUID id, long windowId, String sourceKey, OffsetDateTime windowStart, int revision,
                  OffsetDateTime availableAt, OffsetDateTime watermark, String coverage, String algorithm,
                  String policyVersion, int windowMinutes, int lookbackDays, int minimumSamples,
                  double tolerance, double threshold, String metric, Long observed, int samples,
                  Double mean, Double deviation, Double delta, Double score, String outcome) {}
    record Sample(long windowId, OffsetDateTime windowStart, int revision, long observed) {}
    record Detail(Result result, List<Sample> baseline, List<UUID> fixedAlerts,
                  List<UUID> evidence, int page, int size, boolean hasNext) {}

    List<Result> list(int page, int size) {
        return db.sql(sql.load("anomaly/results.sql") + " ORDER BY w.id DESC,r.metric LIMIT ? OFFSET ?")
                .params(size,(long)page*size).query(Result.class).list();
    }

    Optional<Detail> detail(UUID id, int page, int size) {
        return db.sql(sql.load("anomaly/results.sql") + " WHERE r.id=?").param(id).query(Result.class)
                .optional().map(r -> {
                    var baseline = db.sql(sql.load("anomaly/baseline.sql")).param("window",r.windowId())
                            .param("metric",r.metric()).query(Sample.class).list();
                    var links = db.sql("SELECT alert_id FROM anomaly_link WHERE result_id=? ORDER BY alert_id")
                            .param(id).query(UUID.class).list();
                    long offset = (long)page*size;
                    var evidence = db.sql(sql.load("anomaly/evidence.sql")).param("window",r.windowId())
                            .param("metric",r.metric()).param("size",size).param("offset",offset).query(UUID.class).list();
                    return new Detail(r,baseline,links,evidence,page,size,r.observed()!=null && offset+size<r.observed());
                });
    }
}
