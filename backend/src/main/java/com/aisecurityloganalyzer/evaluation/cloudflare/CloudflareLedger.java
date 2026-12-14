package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Component
final class CloudflareLedger {
    static final class Denied extends RuntimeException {}
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    CloudflareLedger(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout(4);
    }

    private void lock() {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(1002004)");
    }

    UUID reserve(UUID approval, Scenario s) {
        return tx.execute(status -> {
            lock();
            // Keep the full envelope until reconciliation. Rolling limits span UTC month boundaries.
            var ids = jdbc.query("""
                    WITH attempts AS (
                      SELECT u.*, r.attempt_id IS NOT NULL AS reviewed,
                        COALESCE(r.confirmed_neurons, u.confirmed_neurons,
                          CASE WHEN state='RELEASED' THEN 0
                               ELSE greatest(reserved_neurons, estimated_actual_neurons) END) AS debit
                      FROM cloudflare_usage u LEFT JOIN cloudflare_reconciliation r USING(attempt_id)
                    ), period AS (
                      SELECT statement_timestamp() AS t, date_trunc('day',statement_timestamp(),'UTC') AS d,
                             date_trunc('month',statement_timestamp(),'UTC') AS m
                    )
                    INSERT INTO cloudflare_usage(approval_id, scenario, model, prompt_version, purpose, tariff_version,
                        estimated_input_tokens, max_billable_output_tokens, reserved_neurons, estimated_usd)
                    SELECT ?,?,?,?,?,?,?,?,?,? FROM attempts CROSS JOIN period
                    HAVING coalesce(sum(debit) FILTER (WHERE created_at >= d),0) + ? <= 8000
                       AND coalesce(sum(debit) FILTER (WHERE created_at >= m),0) + ? <= 240000
                       AND count(*) FILTER (WHERE outcome='FREE_EXHAUSTED' AND created_at >= d) = 0
                       AND count(*) FILTER (WHERE purpose='CHAT' AND created_at >= d) + ? <= 50
                       AND count(*) FILTER (WHERE created_at > t - interval '1 minute') < 60
                       AND count(*) FILTER (WHERE NOT reviewed AND state IN ('RESERVED','SENDING')) < 2
                       AND count(*) FILTER (WHERE NOT reviewed AND (requires_review OR state='UNKNOWN'
                         OR (state IN ('RESERVED','SENDING') AND created_at < t - interval '45 seconds'))) = 0
                    ON CONFLICT (approval_id,scenario) DO NOTHING RETURNING attempt_id
                    """, (rs, n) -> rs.getObject(1, UUID.class), approval, s.ledgerScenario(), s.model(), s.prompt,
                    s.purpose, Scenario.TARIFF, s.input, s.output, s.reserve(), Scenario.equivalentUsd(s.reserve()),
                    s.reserve(), s.reserve(), s.output == 0 ? 0 : 1);
            if (ids.isEmpty()) throw new Denied();
            return ids.getFirst();
        });
    }

    void sending(UUID id) {
        tx.executeWithoutResult(status -> {
            lock();
            one(jdbc.update("""
                    UPDATE cloudflare_usage SET state='SENDING'
                    WHERE attempt_id=? AND state='RESERVED' AND created_at > statement_timestamp()-interval '5 seconds'
                      AND created_at >= date_trunc('day',statement_timestamp(),'UTC')
                      AND NOT EXISTS (SELECT FROM cloudflare_usage u LEFT JOIN cloudflare_reconciliation r USING(attempt_id)
                          WHERE (r.attempt_id IS NULL AND (u.requires_review OR u.state='UNKNOWN'))
                             OR (u.outcome='FREE_EXHAUSTED' AND u.created_at >= date_trunc('day',statement_timestamp(),'UTC')))
                    """, id));
        });
    }

    void release(UUID id) {
        update("UPDATE cloudflare_usage SET state='RELEASED', outcome='NOT_SENT', completed_at=now(), estimated_usd=0 "
                + "WHERE attempt_id=? AND state='RESERVED'", id);
    }

    void unknown(UUID id, String reason) {
        update("UPDATE cloudflare_usage SET state='UNKNOWN', outcome=?, completed_at=now(), requires_review=true "
                + "WHERE attempt_id=? AND state='SENDING'", reason, id);
    }

    void settle(UUID id, Scenario s, Receipt receipt) {
        var estimate = s.neurons(receipt.input(), receipt.output());
        boolean exceeds = receipt.exceeds(s);
        update("""
                UPDATE cloudflare_usage SET state='SETTLED', completed_at=now(), actual_input_tokens=?,
                  actual_output_tokens=?, reasoning_tokens=?, estimated_actual_neurons=?, estimated_usd=?,
                  outcome=?, requires_review=?
                WHERE attempt_id=? AND scenario=? AND prompt_version IS NOT DISTINCT FROM ? AND state='SENDING'
                """, receipt.input(), receipt.output(), receipt.reasoning(), estimate, Scenario.equivalentUsd(estimate),
                exceeds ? "OVERRUN" : "TOKEN_RECEIPT", exceeds, id, s.ledgerScenario(), s.prompt);
    }

    void business(UUID id, boolean valid) {
        update("""
                UPDATE cloudflare_usage SET business_outcome=?
                WHERE attempt_id=? AND business_outcome IS NULL AND
                  (state='SETTLED' OR (state='UNKNOWN' AND scenario IN ('BATCH','LOOKUP')
                    AND outcome='EMBEDDING_USAGE_MISSING' AND requires_review))
                """, valid ? "VALID" : "INVALID", id);
    }

    private void update(String sql, Object... parameters) {
        tx.executeWithoutResult(status -> {
            lock();
            one(jdbc.update(sql, parameters));
        });
    }

    private static void one(int count) {
        if (count != 1) throw new IllegalStateException("Usage transition rejected");
    }
}
