package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/** No configurable host or HTTP client. */
final class CloudflareTransport {
    static final int MAX_RESPONSE = 256 * 1024;
    enum Error { BAD_REQUEST, AUTH, FORBIDDEN, RETIRED, FREE_EXHAUSTED, CAPACITY, RATE_LIMIT, REDIRECT, SERVER, HTTP, TIMEOUT, CANCELLED, IO }
    static final class Failure extends RuntimeException {
        final Error error;
        final int status;
        final byte[] body;
        Failure(Error error) { this(error, 0, null); }
        Failure(Error error, int status, byte[] body) {
            super(error.name());
            this.error = error;
            this.status = status;
            this.body = body;
        }
    }

    private final String account;
    private final String token;

    CloudflareTransport(String account, String token) {
        if (account == null || !account.matches("[0-9a-fA-F]{32}") ||
                token == null || !token.matches("[A-Za-z0-9._~-]{16,512}")) {
            throw new IllegalArgumentException("Invalid Cloudflare credentials");
        }
        this.account = account;
        this.token = token;
    }

    URI endpoint(Scenario scenario) {
        return URI.create("https://api.cloudflare.com/client/v4/accounts/" + account + "/ai/v1" + scenario.path());
    }

    byte[] send(Scenario scenario, UUID attempt, byte[] body) {
        scenario.checkSize(body.length);
        return business(scenario,attempt,body);
    }

    byte[] business(Scenario scenario, UUID attempt, byte[] body) {
        var request = HttpRequest.newBuilder(endpoint(scenario))
                .header("Authorization", "Bearer " + token)
                .header("X-Request-Id", attempt.toString());
        return post(request, body, Duration.ofSeconds(20));
    }

    // The test fixture supplies its own credential-free builder; live secrets never cross that boundary.
    static byte[] post(HttpRequest.Builder builder, byte[] body, Duration deadline) {
        long end = System.nanoTime() + deadline.toNanos();
        var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .proxy(HttpClient.Builder.NO_PROXY).followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(3)).build();
        try {
            var publisher = HttpRequest.BodyPublishers.ofByteArray(body);
            var used = new AtomicBoolean();
            var request = builder.header("Content-Type", "application/json").timeout(deadline)
                    .POST(HttpRequest.BodyPublishers.fromPublisher(subscriber -> {
                        if (!used.compareAndSet(false, true)) throw new IllegalStateException("Replay denied");
                        publisher.subscribe(subscriber);
                    }, body.length)).build();
            if (System.nanoTime() >= end) throw new Failure(Error.TIMEOUT);
            var pending = client.sendAsync(request, HttpResponse.BodyHandlers.limiting(
                    HttpResponse.BodyHandlers.ofByteArray(), MAX_RESPONSE));
            try {
                var response = pending.get(end - System.nanoTime(), TimeUnit.NANOSECONDS);
                if (response.statusCode() != 200) throw new Failure(
                        classify(response.statusCode(), response.body()), response.statusCode(), response.body());
                return response.body();
            } catch (InterruptedException interrupted) {
                pending.cancel(true);
                Thread.currentThread().interrupt();
                throw new Failure(Error.CANCELLED);
            } catch (TimeoutException timeout) {
                pending.cancel(true);
                throw new Failure(Error.TIMEOUT);
            } catch (ExecutionException failed) {
                throw new Failure(failed.getCause() instanceof HttpTimeoutException ? Error.TIMEOUT : Error.IO);
            }
        } finally {
            client.shutdownNow();
        }
    }

    static Error classify(int status, byte[] body) {
        if (status == 429) {
            try {
                var root = new JsonMapper().readTree(body);
                var code = root.path("errors").path(0).path("code").asString();
                if ("3036".equals(code)) return Error.FREE_EXHAUSTED;
                if ("3040".equals(code)) return Error.CAPACITY;
            } catch (RuntimeException ignored) {
                // No raw provider errors in diagnostics.
            }
        }
        return switch (status) {
            case 400 -> Error.BAD_REQUEST;
            case 401 -> Error.AUTH;
            case 403 -> Error.FORBIDDEN;
            case 410 -> Error.RETIRED;
            case 429 -> Error.RATE_LIMIT;
            default -> status >= 500 ? Error.SERVER : status >= 300 && status < 400 ? Error.REDIRECT : Error.HTTP;
        };
    }
}
