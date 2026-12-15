package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.analysis.model.Analysis.Work;
import com.aisecurityloganalyzer.analysis.model.Analysis.Usage;
import com.aisecurityloganalyzer.analysis.model.Provider;
import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public class CloudBudget {
    static final int LIMIT = 10;
    static final int INPUT = 6144;
    public static final int OUTPUT = 768;
    private final JdbcClient jdbc;
    private final SqlLoader sql;

    CloudBudget(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.sql = sql;
    }

    record Quota(int used, BigDecimal daily, BigDecimal monthly, boolean blocked) {
        boolean admits(BigDecimal reserve, boolean continuation) {
            return !blocked && (continuation || used < LIMIT)
                    && daily.add(reserve).compareTo(BigDecimal.valueOf(700)) <= 0
                    && monthly.add(reserve).compareTo(BigDecimal.valueOf(21700)) <= 0;
        }
    }

    Quota quota() {
        return jdbc.sql(sql.load("analysis/cloud-quota.sql")).query(Quota.class).single();
    }

    public List<Usage> usage(UUID analysis) {
        return jdbc.sql("""
                SELECT purpose,state,input_tokens,output_tokens FROM analysis_cloud_call
                WHERE analysis_id=? ORDER BY reserved_at
                """).param(analysis).query(Usage.class).list();
    }

    boolean eligible(UUID alert, Set<String> sources) {
        return !sources.isEmpty() && jdbc.sql("""
                SELECT EXISTS(SELECT FROM security_alert a JOIN log_source s ON s.id=a.source_id
                    WHERE a.id=:alert AND s.source_key IN (:sources))
                """).param("alert",alert).param("sources",sources).query(Boolean.class).single();
    }

    @Transactional(timeout=4)
    public UUID reserve(Work work, Set<String> sources, Scenario kind) {
        jdbc.sql("SELECT pg_advisory_xact_lock(1004001)").query((rs,n) -> true).single();
        boolean rag = Provider.RAG_PROMPT.equals(work.promptVersion());
        boolean chat = kind == Scenario.ANALYSIS;
        if ((!chat && (!rag || kind != Scenario.BATCH)) || sources.isEmpty()
                || jdbc.sql(sql.load("analysis/cloud-authorize.sql"))
                .param("job",work.id()).param("lease",work.leaseId()).param("sources",sources)
                .param("model",Scenario.GLM).param("prompt",rag ? Provider.RAG_PROMPT : Provider.PROMPT)
                .param("provider",rag ? "CLOUDFLARE_RAG" : "CLOUDFLARE").query(UUID.class).optional().isEmpty()) {
            throw new WebCloud.Denied("CLOUD_NOT_ALLOWED");
        }
        boolean continuation = chat && rag;
        if (continuation && !jdbc.sql("""
                SELECT EXISTS (SELECT FROM analysis_cloud_call WHERE analysis_id=? AND purpose='RERANK'
                  AND reserved_at>=date_trunc('day',statement_timestamp(),'UTC') AND state IN ('SETTLED','UNKNOWN'))
                """).param(work.id()).query(Boolean.class).single()) throw new WebCloud.Denied("CLOUD_NOT_ALLOWED");
        var reserve = kind.neurons(INPUT, chat ? OUTPUT : 0);
        if (!quota().admits(reserve,continuation)) throw new WebCloud.Denied("BUDGET_DENIED");
        return jdbc.sql("""
                INSERT INTO analysis_cloud_call(analysis_id,purpose,model,tariff,reserved_neurons,reserved_at)
                SELECT ?,?,?,?,?,transaction_timestamp()
                WHERE date_trunc('day',transaction_timestamp(),'UTC')=date_trunc('day',clock_timestamp(),'UTC')
                ON CONFLICT DO NOTHING RETURNING id
                """).params(work.id(),chat ? "CHAT" : "RERANK",kind.model(),Scenario.TARIFF,reserve)
                .query(UUID.class).optional().orElseThrow(() -> new WebCloud.Denied("CLOUD_NO_RETRY"));
    }

    void sending(UUID id) {
        if (jdbc.sql("""
                UPDATE analysis_cloud_call SET state='SENDING' WHERE id=? AND state='RESERVED'
                   AND reserved_at>=date_trunc('day',statement_timestamp(),'UTC')
                """).param(id).update()!=1) throw new WebCloud.Denied("CLOUD_NO_RETRY");
    }

    void finish(UUID id, String state, Receipt usage) {
        if (jdbc.sql("""
                UPDATE analysis_cloud_call SET state=:state,input_tokens=:input,output_tokens=:output
                WHERE id=:id AND state='SENDING'
                """).param("state",state).param("input",usage == null ? null : usage.input())
                .param("output",usage == null ? null : usage.output()).param("id",id).update()!=1)
            throw new IllegalStateException("Missing cloud reservation");
    }
}
