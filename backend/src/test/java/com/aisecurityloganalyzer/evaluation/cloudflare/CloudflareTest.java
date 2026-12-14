package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import com.aisecurityloganalyzer.analysis.application.CloudflareChatProbe;
import com.aisecurityloganalyzer.knowledge.embedding.CloudflareEmbeddingPort;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CloudflareTest {
    private static final String ACCOUNT = "a".repeat(32);
    private static final String DUMMY = "synthetic-only-value";

    @Test
    void onlyExplicitIsolatedConfiguration() {
        var env = new StandardEnvironment();
        env.getPropertySources().remove("systemEnvironment");
        env.getPropertySources().remove("systemProperties");
        assertFalse(CloudflareSmoke.requested(env));
        var config = new java.util.HashMap<String,Object>();
        env.getPropertySources().addFirst(new MapPropertySource("test", config));
        config.put("AI_CLOUD_ENABLED", "true");
        assertThrows(IllegalStateException.class, () -> CloudflareSmoke.requested(env));
        config.putAll(Map.of("AI_PROVIDER","cloudflare","ai.smoke","PING","ai.approval","id",
                "spring.main.web-application-type","none"));
        assertTrue(CloudflareSmoke.requested(env));
        config.put("AI_CHAT_MODEL", "other");
        assertThrows(IllegalStateException.class, () -> CloudflareSmoke.requested(env));
        assertThrows(IllegalArgumentException.class, () -> new CloudflareTransport(ACCOUNT, null));
        assertThrows(IllegalArgumentException.class, () -> new CloudflareTransport(null, DUMMY));
        assertThrows(IllegalArgumentException.class, () -> new CloudflareTransport(ACCOUNT, DUMMY + "\n"));
        assertThrows(IllegalArgumentException.class, () -> new CloudflareTransport("../" + ACCOUNT, DUMMY));
    }

    @Test
    void fixedRoutesAndCaps() {
        var client = new CloudflareTransport(ACCOUNT, DUMMY);
        String prefix = "https://api.cloudflare.com/client/v4/accounts/" + ACCOUNT + "/ai/v1/";
        assertEquals(prefix + "embeddings", client.endpoint(Scenario.BATCH).toString());
        assertEquals(prefix + "chat/completions", client.endpoint(Scenario.ANALYSIS).toString());
        for (var s : Scenario.values()) {
            s.checkSize(s.input - 64);
            assertThrows(IllegalArgumentException.class, () -> s.checkSize(s.input - 63));
        }
    }

    @Test
    void exactCostsAndIncompleteReceipts() {
        assertEquals(new BigDecimal("34.560000"), Scenario.ANALYSIS.reserve());
        assertTrue(new Receipt(500,641,null).exceeds(Scenario.ANALYSIS));
        assertEquals(new BigDecimal("0.275200"), Scenario.BATCH.reserve());
        assertEquals(0, Scenario.equivalentUsd(new BigDecimal("1000")).compareTo(new BigDecimal("0.011")));
        String json = """
                {"model":"@cf/zai-org/glm-4.7-flash","usage":{"prompt_tokens":30,"completion_tokens":100,
                "completion_tokens_details":{"reasoning_tokens":60},"total_tokens":130}}
                """;
        assertEquals(new Receipt(30,100,60L), Receipt.parse(Scenario.PING,json.getBytes()).orElseThrow());
        assertThrows(Receipt.InvalidReceipt.class, () -> Receipt.parse(Scenario.BATCH, json.getBytes()));
        for (String bad : new String[]{"{","{}",json.replace("30,", "-1,"),json.replace("130","129"),
                json.replace("30,", "30.0,"),json.replace("usage","ignored"), json+"{}"}) {
            assertThrows(Receipt.InvalidReceipt.class, () -> Receipt.parse(Scenario.PING,bad.getBytes()));
        }
        assertTrue(new Receipt(1,129,null).exceeds(Scenario.PING));
        assertTrue(new Receipt(1,5,6L).exceeds(Scenario.PING));
    }

    @Test
    void onlyMatchingEmbeddingsMayDeferMissingUsage() {
        String prefix = "{\"model\":\"@cf/baai/bge-m3\"";
        assertTrue(Receipt.parse(Scenario.BATCH, (prefix + "}").getBytes()).isEmpty());
        assertTrue(Receipt.parse(Scenario.LOOKUP, (prefix + ",\"usage\":null}").getBytes()).isEmpty());
        for (String suffix : new String[]{",\"error\":{}}", ",\"usage\":{}}", ",\"usage\":false}",
                ",\"usage\":{\"prompt_tokens\":0}}", ",\"usage\":null,\"usage\":null}"}) {
            assertThrows(Receipt.InvalidReceipt.class, () -> Receipt.parse(Scenario.BATCH, (prefix + suffix).getBytes()));
        }
    }

    @Test
    void glmRejectsNonEmptyOrMalformedToolCalls() {
        var json = new JsonMapper();
        for (Object calls : new Object[]{java.util.List.of(), java.util.List.of(Map.of("type","function")), Map.of(), ""}) {
            Runnable ping = () -> CloudflareChatProbe.run(Scenario.PING, body ->
                    json.writeValueAsBytes(Map.of("model",Scenario.GLM,"choices", java.util.List.of(
                            Map.of("finish_reason","stop","message",Map.of("role","assistant",
                                    "content","{\"ok\":true}","tool_calls",calls))))));
            if (calls instanceof java.util.List<?> list && list.isEmpty()) ping.run();
            else assertThrows(RuntimeException.class, ping::run);
        }
    }

    @Test
    void onlyAssistantContentCanSatisfyProbe() {
        var json = new JsonMapper();
        for (String text : new String[]{"", "not-json", "{\"ok\":false}"}) {
            assertThrows(RuntimeException.class, () -> CloudflareChatProbe.run(Scenario.PING, body ->
                    json.writeValueAsBytes(Map.of("model",Scenario.GLM,"choices", java.util.List.of(
                            Map.of("finish_reason","stop","message",Map.of("role","assistant",
                                    "content",text,"reasoning_content","{\"ok\":true}")))))));
        }
    }

    @Test
    void mockAndUnknownRevisionCannotReceiveRealVectors() {
        var port = new CloudflareEmbeddingPort(Scenario.BATCH, body -> fail("Unexpected send"));
        for (String provider : new String[]{"mock","cloudflare"}) {
            var space = new Space(UUID.randomUUID(),provider,Scenario.BGE,"fixture-v1",1024,"synthetic-raw-v1",false);
            assertThrows(IllegalArgumentException.class, () -> port.probe(space));
        }
    }

    @Test
    void classifiesErrorsWithoutEchoingResponse() {
        int[] statuses = {400,401,403,410,429,500,307};
        String[] expected = {"BAD_REQUEST","AUTH","FORBIDDEN","RETIRED","RATE_LIMIT","SERVER","REDIRECT"};
        for (int i=0; i<statuses.length; i++) {
            assertEquals(expected[i], CloudflareTransport.classify(statuses[i], DUMMY.getBytes()).name());
        }
        assertEquals("FREE_EXHAUSTED", CloudflareTransport.classify(429,"{\"errors\":[{\"code\":3036}]}".getBytes()).name());
        assertEquals("CAPACITY", CloudflareTransport.classify(429,"{\"errors\":[{\"code\":3040}]}".getBytes()).name());
    }

    @Test
    void rejectsRedirectsAndOversizeResponsesWithoutRetrying() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0),0);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/", ex -> {
            try (ex) {
                calls.incrementAndGet();
                ex.getRequestBody().readAllBytes();
                if ("/large".equals(ex.getRequestURI().getPath())) {
                    ex.sendResponseHeaders(200, 262145);
                    ex.getResponseBody().write(new byte[262145]);
                } else {
                    ex.getResponseHeaders().add("Location", "/large");
                    ex.sendResponseHeaders(307, -1);
                }
            }
        });
        server.start();
        try {
            var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            for (String path : new String[]{"/", "/large"}) {
                var failure = assertThrows(CloudflareTransport.Failure.class, () -> CloudflareTransport.post(
                        HttpRequest.newBuilder(uri.resolve(path)), new byte[5], Duration.ofSeconds(3)));
                assertEquals(path.equals("/") ? "REDIRECT" : "IO", failure.getMessage());
            }
            assertEquals(2, calls.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void deadlineIncludesSlowBodyAndCancellationStopsPendingCall() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var received = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var handlers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(handlers);
        server.createContext("/", ex -> {
            try (ex) {
                ex.sendResponseHeaders(200,100);
                ex.getResponseBody().write(1);
                ex.getResponseBody().flush();
                received.countDown();
                release.await(6,TimeUnit.SECONDS);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        server.start();
        var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        try {
            var result = new AtomicReference<CloudflareTransport.Error>();
            var worker = Thread.startVirtualThread(() -> {
                try { CloudflareTransport.post(HttpRequest.newBuilder(uri),new byte[1],Duration.ofSeconds(5)); }
                catch (CloudflareTransport.Failure error) { result.set(error.error); }
            });
            assertTrue(received.await(4,TimeUnit.SECONDS));
            worker.interrupt();
            assertTrue(worker.join(Duration.ofSeconds(2)));
            assertEquals(CloudflareTransport.Error.CANCELLED,result.get());
            var error = assertThrows(CloudflareTransport.Failure.class, () ->
                    CloudflareTransport.post(HttpRequest.newBuilder(uri),new byte[1],Duration.ofMillis(250)));
            assertEquals(CloudflareTransport.Error.TIMEOUT,error.error);
        } finally {
            release.countDown();
            server.stop(0);
            handlers.shutdownNow();
            assertTrue(handlers.awaitTermination(3, TimeUnit.SECONDS));
        }
    }
}
