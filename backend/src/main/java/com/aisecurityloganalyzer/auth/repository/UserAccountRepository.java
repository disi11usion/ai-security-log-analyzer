package com.aisecurityloganalyzer.auth.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class UserAccountRepository {

    private final JdbcClient jdbc;
    private final String findByUsername;
    private final String isSessionCurrent;
    private final String bootstrapAdmin;
    private final String grantAdmin;

    UserAccountRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        findByUsername = sql.load("auth/find-by-username.sql");
        isSessionCurrent = sql.load("auth/is-session-current.sql");
        bootstrapAdmin = sql.load("auth/bootstrap-admin.sql");
        grantAdmin = sql.load("auth/grant-admin.sql");
    }

    public Optional<Account> findByUsername(String username) {
        return jdbc.sql(findByUsername).param("username", username)
                .query((row, rowNum) -> new Account(row.getObject("id", UUID.class), row.getString("username"),
                        row.getString("password_hash"), row.getBoolean("enabled"), row.getLong("auth_version"),
                        List.of((String[]) row.getArray("roles").getArray())))
                .optional();
    }

    public boolean isSessionCurrent(UUID id, long version) {
        return jdbc.sql(isSessionCurrent).param("id", id).param("version", version).query(Boolean.class).single();
    }

    @Transactional
    public boolean createInitialAdmin(String username, String passwordHash) {
        Optional<UUID> created = jdbc.sql(bootstrapAdmin).param("username", username)
                .param("passwordHash", passwordHash).query(UUID.class).optional();
        if (created.isEmpty()) {
            return false;
        }
        if (jdbc.sql(grantAdmin).param("userId", created.get()).update() != 1) {
            throw new IllegalStateException("ADMIN role is missing");
        }
        return true;
    }

    public record Account(UUID id, String username, String passwordHash, boolean enabled, long version,
                          List<String> roles) { }
}
