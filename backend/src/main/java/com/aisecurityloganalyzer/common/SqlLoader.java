package com.aisecurityloganalyzer.common;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class SqlLoader {

    private final ResourceLoader resources;
    private final ConcurrentMap<String, String> statements = new ConcurrentHashMap<>();

    public SqlLoader(ResourceLoader resources) {
        this.resources = resources;
    }

    public String load(String path) {
        return statements.computeIfAbsent(path, this::read);
    }

    private String read(String path) {
        String location = "classpath:sql/" + path;
        try (var input = resources.getResource(location).getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            if (sql.isBlank()) {
                throw new IllegalStateException("SQL resource is blank: " + location);
            }
            return sql;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read SQL resource: " + location, exception);
        }
    }
}
