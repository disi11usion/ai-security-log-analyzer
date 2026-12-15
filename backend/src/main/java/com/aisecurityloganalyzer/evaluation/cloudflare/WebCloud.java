package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.analysis.model.Analysis.Work;
import com.aisecurityloganalyzer.analysis.model.Provider;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class WebCloud {
    public static final class Denied extends RuntimeException {
        public Denied(String code) { super(code); }
    }

    public record Status(boolean enabled, boolean eligible, boolean rag, boolean automatic,
                         int used, int limit, boolean blocked, int maxInput, int maxOutput) {}

    private static final Set<String> SAMPLES = Set.of("public-loghub-openssh","public-elastic-nginx","synthetic-nginx-flood");
    private final CloudBudget budget;
    private final Set<String> sources;
    private final Set<String> hashes;
    private final boolean automatic;
    private final CloudflareTransport transport;

    public WebCloud(CloudBudget budget, Environment env) {
        this.budget = budget;
        sources = values(env,"AI_WEB_SOURCES");
        hashes = values(env,"AI_WEB_KNOWLEDGE_SHA256");
        automatic = "true".equals(env.getProperty("AI_WEB_AUTOMATIC"));
        transport = connect(env);
    }

    private static Set<String> values(Environment env, String name) {
        return Arrays.stream(env.getProperty(name,"").split(",")).map(String::strip)
                .filter(s -> !s.isBlank()).collect(Collectors.toUnmodifiableSet());
    }

    // Spring imports .env as properties, retaining dotenv's optional outer quotes.
    static String credential(String raw) {
        if (raw == null) return null;
        String value = raw.strip();
        if (value.length() >= 2 && (value.startsWith("\"") || value.startsWith("'"))
                && value.charAt(0) == value.charAt(value.length()-1)) {
            return value.substring(1,value.length()-1);
        }
        return value;
    }

    private CloudflareTransport connect(Environment env) {
        if (!"true".equals(env.getProperty("AI_WEB_CLOUDFLARE"))
                || !"FREE".equals(env.getProperty("AI_WEB_PLAN"))
                || sources.isEmpty() || !SAMPLES.containsAll(sources)
                || !hashes.stream().allMatch(h -> h.matches("[a-f0-9]{64}"))
                || !"127.0.0.1".equals(env.getProperty("server.address"))
                || !Boolean.getBoolean("jdk.httpclient.disableRetryConnect")
                || System.getProperty("jdk.httpclient.HttpClient.log") != null
                || System.getProperty("javax.net.debug") != null
                || System.getProperty("jdk.internal.httpclient.disableHostnameVerification") != null
                || !"0".equals(env.getProperty("analysis.chat.fixture-port","0"))
                || !"0".equals(env.getProperty("knowledge.embedding.bge-fixture-port","0"))
                || System.getProperty("jdk.httpclient.enableAllMethodRetry") != null) return null;
        try {
            return new CloudflareTransport(credential(env.getProperty("CLOUDFLARE_ACCOUNT_ID")),
                    credential(env.getProperty("CLOUDFLARE_API_TOKEN")));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public Status status(UUID alert) {
        var quota = budget.quota();
        boolean enabled = supports(Provider.CLOUDFLARE,false);
        return new Status(enabled,enabled && budget.eligible(alert,sources), enabled && !hashes.isEmpty(),
                enabled && automatic,quota.used(),CloudBudget.LIMIT,quota.blocked(),CloudBudget.INPUT,CloudBudget.OUTPUT);
    }

    public boolean supports(Provider provider, boolean auto) {
        return transport != null && (!auto || automatic) && (provider != Provider.CLOUDFLARE_RAG || !hashes.isEmpty())
                && !LocalDate.now(ZoneOffset.UTC).isAfter(LocalDate.of(2026,12,29));
    }

    public Set<String> approvedHashes() { return hashes; }

    byte[] send(Scenario kind, UUID id, byte[] body) {
        return transport.business(kind,id,body);
    }

    public byte[] exchange(Work work, Scenario kind, byte[] body) {
        var provider = Provider.RAG_PROMPT.equals(work.promptVersion()) ? Provider.CLOUDFLARE_RAG : Provider.CLOUDFLARE;
        if (!supports(provider,work.automatic()) || body.length==0 || body.length+64>CloudBudget.INPUT
                || Thread.currentThread().isInterrupted()) throw new Denied("CLOUD_NOT_ALLOWED");
        UUID id = budget.reserve(work,sources,kind);
        budget.sending(id);
        Receipt usage = null;
        String state = "UNKNOWN";
        try {
            byte[] response = send(kind,id,body);
            usage = Receipt.parse(kind,response).orElse(null);
            if (usage!=null) {
                if (usage.input()>CloudBudget.INPUT || usage.output()>(kind==Scenario.BATCH ? 0 : CloudBudget.OUTPUT)
                        || usage.reasoning()!=null && usage.reasoning()>usage.output()) {
                    state = "OVER_LIMIT";
                    throw new Denied("BUDGET_DENIED");
                }
                state = "SETTLED";
            }
            return response;
        } catch (CloudflareTransport.Failure failure) {
            if (failure.error==CloudflareTransport.Error.FREE_EXHAUSTED) state = "EXHAUSTED";
            throw new Denied("CLOUD_FAILED");
        } catch (Receipt.InvalidReceipt invalid) {
            throw new Denied("CLOUD_FAILED");
        } finally {
            budget.finish(id,state,usage);
        }
    }
}
