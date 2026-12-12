package com.aisecurityloganalyzer.common;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.function.Function;

/** Test transports have fixed routes and cannot target a cloud host. */
public enum LoopbackFixture {
    EMBEDDINGS("/ai/v1/embeddings", 1024 * 1024),
    CHAT("/v1/chat/completions", 128 * 1024);

    private final String path;
    private final int limit;

    LoopbackFixture(String path, int limit) {
        this.path = path;
        this.limit = limit;
    }

    public Function<byte[], byte[]> client(int port) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid fixture port");
        }
        var endpoint = URI.create("http://127.0.0.1:" + port + path);
        return body -> post(endpoint, body, limit);
    }

    private static byte[] post(URI endpoint, byte[] body, int limit) {
        try {
            var connection = (HttpURLConnection) endpoint.toURL().openConnection(Proxy.NO_PROXY);
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(1000);
                connection.setReadTimeout(3000);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(body.length);
                try (var out = connection.getOutputStream()) {
                    out.write(body);
                }
                if (connection.getResponseCode() != 200) {
                    throw new IllegalStateException("Model fixture rejected request");
                }
                try (var in = connection.getInputStream()) {
                    byte[] response = in.readNBytes(limit + 1);
                    if (response.length > limit) {
                        throw new IllegalStateException("Model fixture response exceeds limit");
                    }
                    return response;
                }
            } finally {
                connection.disconnect();
            }
        } catch (IOException unavailable) {
            throw new IllegalStateException("Model fixture unavailable");
        }
    }
}
