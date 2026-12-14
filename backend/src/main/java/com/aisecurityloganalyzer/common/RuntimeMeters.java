package com.aisecurityloganalyzer.common;

import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.logging.LoggingMeterRegistry;
import io.micrometer.core.instrument.logging.LoggingRegistryConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class RuntimeMeters {
    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    MeterRegistry workerRegistry(@Value("${runtime.metrics.log-enabled:false}") boolean log) {
        if (!log) return new SimpleMeterRegistry();
        return LoggingMeterRegistry.builder(LoggingRegistryConfig.DEFAULT)
                .threadFactory(Thread.ofVirtual().name("runtime-metrics-", 0)
                        .inheritInheritableThreadLocals(false).factory()).build();
    }

    @Bean
    QueueDepth queueDepth(MeterRegistry registry, HikariDataSource primary) {
        primary.setMetricRegistry(registry);
        var depth = new QueueDepth(primary);
        for (String workload : List.of("detection", "analysis-dispatch", "analysis", "vector-index")) {
            Gauge.builder("worker.queue.pending", depth, d -> d.pending(workload))
                    .tag("workload", workload).register(registry);
        }
        Gauge.builder("provider.active", LoopbackFixture.INDEX, ignored -> LoopbackFixture.inFlight())
                .tag("kind", "loopback").register(registry);
        return depth;
    }

    /** One bounded query per scrape window. Never run it from the poll or claim transaction. */
    static final class QueueDepth {
        private final JdbcTemplate db;
        private long next;
        private Map<String, Long> counts;

        QueueDepth(HikariDataSource source) {
            db = new JdbcTemplate(source);
            db.setQueryTimeout(2);
        }

        synchronized double pending(String workload) {
            long now = System.nanoTime();
            if (counts == null || now - next >= 0) {
                counts = Map.of();
                next = now + TimeUnit.SECONDS.toNanos(30);
                try {
                    counts = db.queryForObject("""
                            SELECT (SELECT count(*) FROM detection_task WHERE status='PENDING'),
                                   (SELECT count(*) FROM analysis_intent WHERE state='PENDING'),
                                   (SELECT count(*) FROM alert_analysis WHERE status='PENDING'),
                                   (SELECT count(*) FROM knowledge_index WHERE status='PENDING')
                            """, (row, n) -> Map.of("detection", row.getLong(1), "analysis-dispatch", row.getLong(2),
                            "analysis", row.getLong(3), "vector-index", row.getLong(4)));
                } catch (org.springframework.dao.DataAccessException unavailable) {
                    return Double.NaN;
                }
            }
            return counts.containsKey(workload) ? counts.get(workload) : Double.NaN;
        }
    }
}
