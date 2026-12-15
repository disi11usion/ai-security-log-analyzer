package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.SecurityLogAnalyzerApplication;
import com.aisecurityloganalyzer.analysis.model.Provider;
import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** test-classes only. No live transport or credential, including in the positive path. */
public class OfflineWebChecks {
    public static void main(String[] args) {
        new SpringApplicationBuilder(SecurityLogAnalyzerApplication.class,OfflineWebChecks.class)
                .run("--AI_WEB_SOURCES=public-loghub-openssh", "--AI_WEB_AUTOMATIC=true",
                        "--AI_WEB_KNOWLEDGE_SHA256=47c875f6f7502099c9d69c2990ddcb48eeb640ba0585929acba7a3345434de3f");
    }

    @Bean @Primary
    WebCloud offline(CloudBudget budget, Environment env) {
        return new WebCloud(budget,env) {
            private final JsonMapper json = new JsonMapper();

            @Override public boolean supports(Provider p, boolean auto) { return true; }

            @Override byte[] send(Scenario kind, UUID id, byte[] body) {
                String payload = new String(body,StandardCharsets.UTF_8);
                if (payload.contains("192.0.2.") || payload.contains("private-") || payload.contains("loghub")
                        || payload.contains("2026-") || payload.contains("logId")) throw new IllegalStateException();
                var request = json.readTree(body);
                if (kind==Scenario.BATCH) {
                    float[] v = new float[1024];
                    v[1]=1;
                    if (request.path("input").size()!=2) throw new IllegalStateException();
                    return json.writeValueAsBytes(Map.of("model",kind.model(),"data",List.of(
                            Map.of("index",1,"embedding",v),Map.of("index",0,"embedding",v))));
                }
                var data = json.readTree(request.path("messages").get(1).path("content").asString());
                if (data.path("observed").asInt()==6)
                    throw new CloudflareTransport.Failure(CloudflareTransport.Error.TIMEOUT);
                var result = json.createObjectNode();
                for (String field : List.of("summary","suspectedThreatType","evidenceReason","alternativeExplanation",
                        "falsePositiveConsideration","investigationStep","mitigation","hypothesis")) result.put(field,"review");
                result.put("assessedSeverity","HIGH");
                result.put("evidenceAlias","E1");
                if (data.has("knowledge")) result.put("knowledgeReason","reference");
                return json.writeValueAsBytes(Map.of("model",kind.model(),
                        "usage", Map.of("prompt_tokens",300,"completion_tokens",140),
                        "choices", List.of(Map.of("finish_reason","stop",
                                "message",Map.of("role","assistant","content",result.toString())))));
            }
        };
    }
}
