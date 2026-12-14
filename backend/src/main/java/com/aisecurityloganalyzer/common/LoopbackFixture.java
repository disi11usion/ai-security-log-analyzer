package com.aisecurityloganalyzer.common;

import com.aisecurityloganalyzer.model.FixtureLedger;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.concurrent.Semaphore;
import java.util.function.Function;

/** Closed synthetic destinations. No provider URL, proxy, credentials or redirects. */
public enum LoopbackFixture {
    INDEX("/ai/v1/embeddings", "@cf/baai/bge-m3", 256 * 1024, 1024 * 1024),
    QUERY("/ai/v1/embeddings", "@cf/baai/bge-m3", 32 * 1024, 1024 * 1024),
    CHAT("/v1/chat/completions", "loopback-chat-v1", 32 * 1024, 128 * 1024);

    public static final class RetryableQuery extends RuntimeException {}

    private static final Semaphore SLOTS = new Semaphore(4);
    static int inFlight() { return 4 - SLOTS.availablePermits(); }
    private final String path;
    private final String model;
    private final int inputLimit;
    private final int outputLimit;

    LoopbackFixture(String path, String model, int inputLimit, int outputLimit) {
        this.path = path;
        this.model = model;
        this.inputLimit = inputLimit;
        this.outputLimit = outputLimit;
    }

    public Function<byte[], byte[]> client(int port, FixtureLedger ledger) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid fixture port");
        }
        var endpoint = URI.create("http://127.0.0.1:" + port + path);
        return body -> {
            if (body.length == 0 || body.length > inputLimit) {
                throw new IllegalArgumentException("Invalid fixture payload size");
            }
            if (!SLOTS.tryAcquire()) {
                throw new IllegalStateException("Fixture concurrency limit");
            }
            try {
                return post(endpoint, body, ledger);
            } finally {
                SLOTS.release();
            }
        };
    }

    private byte[] post(URI endpoint, byte[] body, FixtureLedger ledger) {
        var id = ledger.reserve(name(), model, body.length + outputLimit);
        HttpURLConnection connection = null;
        boolean sending = false;
        String outcome = "UNAVAILABLE";
        try {
            connection = (HttpURLConnection) endpoint.toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(1000);
            connection.setReadTimeout(3000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            if (Thread.currentThread().isInterrupted()) {
                throw new IOException();
            }
            ledger.transition(id, "RESERVED", "SENDING", null, null);
            sending = true;
            try (var out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            // Only the synthetic query fixture can explicitly attest non-processing.
            if (this == QUERY && status == 429 && "0".equals(connection.getHeaderField("Retry-After"))
                    && "true".equals(connection.getHeaderField("X-Fixture-Not-Processed"))) {
                ledger.transition(id, "SENDING", "SETTLED", 0, "RATE_LIMITED_UNBILLED");
                throw new RetryableQuery();
            }
            if (status != 200) {
                outcome = status == 429 ? "RATE_LIMITED" : "REJECTED";
                throw new IOException();
            }
            try (var in = connection.getInputStream()) {
                byte[] response = in.readNBytes(outputLimit + 1);
                long expected = connection.getContentLengthLong();
                if (response.length > outputLimit || (expected >= 0 && response.length != expected)) {
                    outcome = "INVALID_SIZE";
                    throw new IOException();
                }
                ledger.transition(id, "SENDING", "SETTLED", body.length + response.length, "HTTP_OK");
                return response;
            }
        } catch (IOException failure) {
            if (sending) {
                ledger.transition(id, "SENDING", "UNKNOWN", null, outcome);
            } else {
                ledger.transition(id, "RESERVED", "RELEASED", 0, outcome);
            }
            throw new IllegalStateException("Model fixture unavailable");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
