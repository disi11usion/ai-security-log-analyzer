package com.aisecurityloganalyzer.demo.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

public record ImportRequest(String route, UUID key, String digest) {
    private static final JsonMapper JSON = new JsonMapper();

    public static ImportRequest of(String route, String key, Object... fields) {
        if (key != null && !key.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Idempotency-Key");
        }
        try {
            var sha = MessageDigest.getInstance("SHA-256");
            return new ImportRequest(route, key == null ? null : UUID.fromString(key),
                    HexFormat.of().formatHex(sha.digest(JSON.writeValueAsBytes(fields))));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
