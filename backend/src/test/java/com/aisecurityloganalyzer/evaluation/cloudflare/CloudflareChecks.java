package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/** Launched only in an isolated database by check-core.py. No provider credentials or live transport. */
public final class CloudflareChecks {
    private final JdbcTemplate jdbc;
    private final CloudflareLedger ledger;

    private CloudflareChecks(DriverManagerDataSource db) {
        jdbc = new JdbcTemplate(db);
        ledger = new CloudflareLedger(jdbc, new DataSourceTransactionManager(db));
    }

    public static void main(String[] args) throws Exception {
        var db = new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:" + Integer.parseInt(System.getenv("PGPORT"))
                + "/auth_test_ai002d", "engtest", System.getenv("PGPASSWORD"));
        var checks = new CloudflareChecks(db);
        if (args[0].equals("race")) {
            try {
                checks.ledger.reserve(UUID.randomUUID(), Scenario.ANALYSIS);
                System.out.println("GRANTED");
            } catch (CloudflareLedger.Denied denied) {
                System.out.println("DENIED");
            }
            return;
        }
        Flyway.configure().dataSource(db).target("010").load().migrate();
        UUID previous = checks.jdbc.queryForObject("SELECT active_space_id FROM knowledge_catalog",UUID.class);
        Flyway.configure().dataSource(db).load().migrate();
        check(previous.equals(checks.jdbc.queryForObject("SELECT active_space_id FROM knowledge_catalog",UUID.class)));
        checks.probes(Integer.parseInt(args[0]));
        checks.accounting();
        System.out.println("CLOUDFLARE_CHECKS_PASS");
    }

    private void probes(int port) throws Exception {
        var space = jdbc.queryForObject("SELECT * FROM embedding_space WHERE provider='cloudflare'",
                (rs, i) -> new Space(rs.getObject("id", UUID.class),rs.getString("provider"),rs.getString("model"),
                        rs.getString("model_revision"),rs.getInt("dimensions"),rs.getString("preprocessor"),false));
        var files = new CaptureFiles(Path.of(""));
        var capture = new ChatCapture(files, List.of());
        var executor = new ProbeExecutor(ledger, (s,id,body) -> CloudflareTransport.post(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + s.path())),body,Duration.ofSeconds(5)), capture);
        var approval = UUID.randomUUID();
        for (var scenario : List.of(Scenario.BATCH, Scenario.LOOKUP, Scenario.PING, Scenario.ANALYSIS)) executor.run(approval, scenario, space);
        check(count("business_outcome='VALID' AND state='SETTLED'") == 4);
        check(count("scenario='ANALYSIS' AND prompt_version='glm-ssh-assessment-v3' AND max_billable_output_tokens=640") == 1);
        denied(() -> executor.run(approval, Scenario.ANALYSIS, space));
        denied(() -> executor.run(approval, Scenario.BATCH, space));

        var successId = jdbc.queryForObject("SELECT attempt_id FROM cloudflare_usage WHERE scenario='ANALYSIS'", UUID.class);
        var saved = files.load(successId);
        var metadata = ChatCapture.JSON.readTree(saved.metadata());
        check(approval.toString().equals(metadata.path("approvalId").asString()));
        check(metadata.at("/usage/input").asInt() == 100 && metadata.path("estimatedNeurons").asDouble() > 0);
        check("VALID".equals(metadata.path("outcome").asString()));
        check(ChatReplay.run(files,successId.toString()) == 0);
        check(count("true") == 4);
        System.out.println("REPLAY_ID=" + successId);
        var missing = new ProbeExecutor(ledger, (s,id,body) -> """
                {"model":"@cf/zai-org/glm-4.7-flash","usage":{"prompt_tokens":43,"completion_tokens":12},
                 "choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"{}"}}]}
                """.getBytes(), capture);
        rejected(() -> missing.run(UUID.randomUUID(), Scenario.ANALYSIS, space));
        UUID badId = jdbc.queryForObject("""
                SELECT attempt_id FROM cloudflare_usage WHERE state='SETTLED' AND business_outcome='INVALID'
                AND actual_input_tokens=43 AND actual_output_tokens=12
                """, UUID.class);
        var bad = ChatCapture.JSON.readTree(files.load(badId).metadata());
        check("INVALID_FIELDS".equals(bad.path("outcome").asString()) && bad.path("missing").size() == 10);
        check(ChatReplay.run(files,badId.toString()) == 1);
        check(count("true") == 5);
        // A regular file as parent guarantees failure even when tests run with elevated permissions.
        var unwritable = new ChatCapture(new CaptureFiles(java.nio.file.Files.createTempFile(Path.of(""), "blocked", ".tmp")), List.of());
        var blocked = new ProbeExecutor(ledger, (s,id,body) -> saved.response(), unwritable);
        blocked.run(UUID.randomUUID(), Scenario.ANALYSIS, space);
        check(count("state='SETTLED' AND scenario='ANALYSIS' AND business_outcome='VALID' AND actual_output_tokens=64") == 2);

        for (var sample : List.of(Scenario.SSH_C2, Scenario.SSH_C3, Scenario.SSH_C4, Scenario.SSH_C5, Scenario.SSH_C6)) {
            denied(() -> executor.run(approval, sample, space));
            var permit = UUID.randomUUID();
            executor.run(permit, sample, space);
            denied(() -> executor.run(permit, sample, space));
            var caseId = jdbc.queryForObject("""
                    SELECT attempt_id FROM cloudflare_usage WHERE approval_id=? AND scenario='ANALYSIS'
                    AND prompt_version=? AND state='SETTLED' AND business_outcome='VALID'
                    """, UUID.class, permit, sample.prompt);
            check(ChatReplay.run(files, caseId.toString()) == 0);
        }

        var httpError = new ProbeExecutor(ledger, (s,id,body) -> {
            throw new CloudflareTransport.Failure(CloudflareTransport.Error.CAPACITY, 429, "{\"errors\":[]}".getBytes());
        }, capture);
        rejected(() -> httpError.run(UUID.randomUUID(), Scenario.ANALYSIS, space));
        var failedId = jdbc.queryForObject("SELECT attempt_id FROM cloudflare_usage WHERE outcome='CAPACITY' AND state='UNKNOWN'", UUID.class);
        check(ChatCapture.JSON.readTree(files.load(failedId).metadata()).path("httpStatus").asInt() == 429);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.ANALYSIS));
        reconcile();

        var invalid = new ProbeExecutor(ledger, (s,id,body) -> """
                {"model":"@cf/zai-org/glm-4.7-flash","usage":{"prompt_tokens":42,"completion_tokens":32},"choices":[]}
                """.getBytes());
        rejected(() -> invalid.run(UUID.randomUUID(), Scenario.PING, space));
        check(count("state='SETTLED' AND business_outcome='INVALID' AND actual_input_tokens=42") == 1);
        var unknown = new ProbeExecutor(ledger, (s,id,body) -> "{}".getBytes());
        rejected(() -> unknown.run(UUID.randomUUID(), Scenario.PING, space));
        check(count("state='UNKNOWN' AND outcome='INVALID_RECEIPT' AND reserved_neurons>0 AND actual_input_tokens IS NULL") == 1);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.PING));
        reconcile();

        // Stage B: valid-looking batch vectors do not establish billable token counts.
        var vector = "[1" + ",0".repeat(1023) + "]";
        var batch = """
                {"model":"@cf/baai/bge-m3","data":[{"index":0,"embedding":%s},{"index":1,"embedding":%s}]}
                """.formatted(vector, vector);
        var noUsage = new ProbeExecutor(ledger, (s,id,body) -> batch.getBytes());
        var batchApproval = UUID.randomUUID();
        rejected(() -> noUsage.run(batchApproval, Scenario.BATCH, space));
        check(count("""
                scenario='BATCH' AND state='UNKNOWN' AND outcome='EMBEDDING_USAGE_MISSING' AND requires_review
                AND reserved_neurons=0.275200 AND actual_input_tokens IS NULL AND estimated_actual_neurons IS NULL
                AND business_outcome='VALID'
                """) == 1);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.PING));
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.ANALYSIS));
        reconcile();
        denied(() -> ledger.reserve(batchApproval, Scenario.BATCH));
        ledger.release(ledger.reserve(batchApproval, Scenario.PING));

        var duplicate = new ProbeExecutor(ledger, (s,id,body) -> batch.replace("\"index\":1", "\"index\":0").getBytes());
        rejected(() -> duplicate.run(UUID.randomUUID(), Scenario.BATCH, space));
        check(count("state='UNKNOWN' AND outcome='EMBEDDING_USAGE_MISSING' AND business_outcome='INVALID'") == 1);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.PING));
        reconcile();
    }

    private void accounting() {
        UUID first = ledger.reserve(UUID.randomUUID(), Scenario.PING);
        UUID second = ledger.reserve(UUID.randomUUID(), Scenario.BATCH);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.PING));
        try {
            jdbc.update("INSERT INTO cloudflare_reconciliation(attempt_id,confirmed_neurons,evidence_id) VALUES (?,0,gen_random_uuid())", first);
            throw new AssertionError();
        } catch (org.springframework.dao.DataAccessException expected) {
            check(count("state='RESERVED'") == 2);
        }
        ledger.release(second);
        ledger.sending(first);
        rejected(() -> ledger.release(first));
        var over = new Receipt(1500, 2001, 800L);
        ledger.settle(first, Scenario.PING, over);
        rejected(() -> ledger.settle(first, Scenario.PING, over));
        check(count("requires_review AND actual_output_tokens=2001 AND reasoning_tokens=800") == 1);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.ANALYSIS));
        reconcile();

        // Synthetic history exercises UTC boundaries irrespective of database/session time zone.
        hold(240001, "date_trunc('month',now(),'UTC') - interval '1 second'");
        ledger.release(ledger.reserve(UUID.randomUUID(), Scenario.BATCH));
        hold(8001, "date_trunc('day',now(),'UTC') - interval '1 second'");
        ledger.release(ledger.reserve(UUID.randomUUID(), Scenario.BATCH));
        hold(240001, "date_trunc('month',now(),'UTC')");
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.BATCH));
        jdbc.update("UPDATE cloudflare_usage SET created_at=now()-interval '90 days' WHERE model='test'");
        // A confirmed zero charge does not restore a provider's exhausted free allowance.
        UUID exhausted = ledger.reserve(UUID.randomUUID(), Scenario.PING);
        ledger.sending(exhausted);
        ledger.unknown(exhausted, "FREE_EXHAUSTED");
        jdbc.update("INSERT INTO cloudflare_reconciliation(attempt_id,confirmed_neurons,evidence_id) VALUES (?,0,gen_random_uuid())", exhausted);
        denied(() -> ledger.reserve(UUID.randomUUID(), Scenario.BATCH));
        jdbc.update("UPDATE cloudflare_usage SET created_at=now()-interval '90 days' WHERE attempt_id=?", exhausted);
        // Leave just enough room for one analysis from two independent processes.
        jdbc.update("""
                INSERT INTO cloudflare_usage(approval_id,scenario,model,purpose,tariff_version,
                    estimated_input_tokens,max_billable_output_tokens,reserved_neurons,estimated_usd,state,completed_at,
                    actual_input_tokens,actual_output_tokens,estimated_actual_neurons)
                SELECT gen_random_uuid(),'BATCH','test','INDEX','test',1,0,
                    8000-?-sum(coalesce(r.confirmed_neurons,u.reserved_neurons)),0,'SETTLED',now(),1,0,1
                FROM cloudflare_usage u LEFT JOIN cloudflare_reconciliation r USING(attempt_id)
                WHERE created_at >= date_trunc('day',now(),'UTC') AND state<>'RELEASED'
                """, Scenario.ANALYSIS.reserve());
    }

    private void hold(int amount, String when) {
        jdbc.update("""
                INSERT INTO cloudflare_usage(approval_id,scenario,model,purpose,tariff_version,
                    estimated_input_tokens,max_billable_output_tokens,reserved_neurons,estimated_usd,state,
                    completed_at,actual_input_tokens,actual_output_tokens,estimated_actual_neurons,created_at)
                VALUES(gen_random_uuid(),'BATCH','test','INDEX','test',1,0,?,0,'SETTLED',now(),1,0,1,
                """ + when + ")", amount);
    }

    private void reconcile() {
        jdbc.update("""
                INSERT INTO cloudflare_reconciliation(attempt_id,confirmed_neurons,evidence_id)
                SELECT attempt_id,100,gen_random_uuid() FROM cloudflare_usage WHERE requires_review
                ON CONFLICT DO NOTHING
                """);
    }

    private int count(String filter) {
        return jdbc.queryForObject("SELECT count(*) FROM cloudflare_usage WHERE " + filter,Integer.class);
    }

    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void denied(Runnable action) {
        try { action.run(); throw new AssertionError(); }
        catch (CloudflareLedger.Denied expected) { }
    }
    private static void rejected(Runnable action) {
        try { action.run(); throw new AssertionError(); }
        catch (IllegalStateException expected) { }
    }
}
