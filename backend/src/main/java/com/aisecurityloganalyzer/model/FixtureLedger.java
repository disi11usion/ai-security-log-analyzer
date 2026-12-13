package com.aisecurityloganalyzer.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/** Synthetic byte quotas. Never used for provider pricing or real traffic. */
@Component
public final class FixtureLedger {
    public static final class BudgetDenied extends RuntimeException {}
    private static final Logger LOG = LoggerFactory.getLogger(FixtureLedger.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final long daily;
    private final long monthly;

    FixtureLedger(JdbcTemplate jdbc, PlatformTransactionManager manager,
                  @Value("${analysis.fixture.daily-bytes:67108864}") long daily,
                  @Value("${analysis.fixture.monthly-bytes:268435456}") long monthly) {
        this.jdbc = jdbc;
        this.daily = daily;
        this.monthly = monthly;
        tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public UUID reserve(String purpose, String model, int maximum) {
        return tx.execute(status -> {
            // Separate statements: after waiting for another reserver, take a fresh snapshot.
            jdbc.queryForList("SELECT pg_advisory_xact_lock(1002003)");
            var ids = jdbc.query("""
                    INSERT INTO fixture_usage(purpose, model, reserved)
                    SELECT ?, ?, ? FROM fixture_usage
                    WHERE created_at >= least(date_trunc('month', statement_timestamp(), 'UTC'),
                                              statement_timestamp() - interval '1 minute')
                    HAVING COALESCE(sum(COALESCE(actual, reserved)) FILTER
                           (WHERE created_at >= date_trunc('month', statement_timestamp(), 'UTC')), 0) + ? <= ?
                       AND COALESCE(sum(COALESCE(actual, reserved)) FILTER
                           (WHERE created_at >= date_trunc('day', statement_timestamp(), 'UTC')), 0) + ? <= ?
                       AND count(*) FILTER (WHERE created_at > statement_timestamp() - interval '1 minute') < 120
                    RETURNING attempt_id
                    """, (row, index) -> row.getObject(1, UUID.class), purpose, model, maximum,
                    maximum, monthly, maximum, daily);
            if (ids.isEmpty()) {
                LOG.warn("fixture purpose={} outcome=BUDGET_DENIED", purpose);
                throw new BudgetDenied();
            }
            return ids.getFirst();
        });
    }

    public void transition(UUID id, String from, String to, Integer actual, String outcome) {
        tx.executeWithoutResult(status -> {
            if (jdbc.update("""
                    UPDATE fixture_usage SET state=?, actual=?, outcome=? WHERE attempt_id=? AND state=?
                    """, to, actual, outcome, id, from) != 1) {
                throw new IllegalStateException("Invalid fixture usage transition");
            }
        });
        LOG.info("fixture attempt={} state={} outcome={}", id, to, outcome);
    }
}
