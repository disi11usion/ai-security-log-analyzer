package com.aisecurityloganalyzer.demo.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class LogSourceRepository {

    private final JdbcClient jdbc;
    private final String insertIfAbsent;
    private final String lockByKey;

    LogSourceRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.insertIfAbsent = sql.load("source/insert-if-absent.sql");
        this.lockByKey = sql.load("source/lock-by-key.sql");
    }

    public UUID ensureAndLock(String sourceKey) {
        jdbc.sql(insertIfAbsent).param("key", sourceKey).update();
        return jdbc.sql(lockByKey).param("key", sourceKey).query(UUID.class).single();
    }
}
