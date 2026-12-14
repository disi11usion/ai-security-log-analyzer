package com.aisecurityloganalyzer.analysis.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/** The private pool is never a Spring DataSource candidate for Session, Flyway or ordinary transactions. */
@Component
@ConditionalOnWebApplication
public final class AnalysisRenewal {
    private final HikariDataSource pool;
    private final TransactionTemplate transaction;
    private final JdbcClient jdbc;
    private final String statement;
    private final MeterRegistry registry;

    public AnalysisRenewal(HikariDataSource primary, SqlLoader sql, MeterRegistry registry) {
        this.registry = registry;
        statement = sql.load("analysis/renew.sql");
        var config = new HikariConfig();
        config.setJdbcUrl(primary.getJdbcUrl());
        config.setCredentials(primary.getCredentials());
        config.setSchema(primary.getSchema());
        config.setConnectionInitSql(primary.getConnectionInitSql());
        config.setMetricRegistry(registry);
        config.setPoolName("analysis-renewal");
        config.setMinimumIdle(0);
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(1000);
        config.setValidationTimeout(500);
        // Bound driver I/O as well as the transaction. Do not mutate the primary's properties.
        var properties = new java.util.Properties();
        properties.putAll(primary.getDataSourceProperties());
        properties.setProperty("socketTimeout", "4");
        properties.setProperty("connectTimeout", "2");
        config.setDataSourceProperties(properties);
        pool = new HikariDataSource(config);
        jdbc = JdbcClient.create(pool);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(pool));
        transaction.setTimeout(3);
    }

    public boolean renew(UUID id, UUID lease) {
        try {
            boolean updated = Boolean.TRUE.equals(transaction.execute(status -> jdbc.sql(statement)
                    .param("id", id).param("lease", lease).update() == 1));
            registry.counter("analysis.renewal", "outcome", updated ? "renewed" : "lost").increment();
            return updated;
        } catch (RuntimeException failure) {
            registry.counter("analysis.renewal", "outcome", "unavailable").increment();
            throw failure;
        }
    }

    @PreDestroy
    void close() {
        pool.close();
    }
}

/** Reserve before the first connection (including Flyway) rather than resizing an already filled pool. */
@Component
@ConditionalOnWebApplication
final class RenewalCapacity implements BeanPostProcessor {
    @Override public Object postProcessBeforeInitialization(Object bean, String name) {
        if (bean instanceof HikariDataSource dataSource && "dataSource".equals(name)) {
            int total = dataSource.getMaximumPoolSize();
            if (total < 2 || dataSource.isRunning()) {
                throw new IllegalStateException("Reserve one renewal connection before starting the Web pool (total >= 2)");
            }
            dataSource.setMaximumPoolSize(total - 1);
            if (dataSource.getMinimumIdle() > total - 1) dataSource.setMinimumIdle(total - 1);
        }
        return bean;
    }
}
