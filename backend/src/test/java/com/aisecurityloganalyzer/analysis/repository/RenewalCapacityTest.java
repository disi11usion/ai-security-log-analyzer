package com.aisecurityloganalyzer.analysis.repository;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RenewalCapacityTest {
    @Test void reserveWithinConfiguredBudgetAndRejectInsufficientCapacity() {
        var capacity = new RenewalCapacity();
        try (var primary = new HikariDataSource()) {
            primary.setMaximumPoolSize(1);
            assertThrows(IllegalStateException.class, () -> capacity.postProcessBeforeInitialization(primary, "dataSource"));
            primary.setMaximumPoolSize(6);
            primary.setMinimumIdle(6);
            capacity.postProcessBeforeInitialization(primary, "dataSource");
            assertEquals(5, primary.getMaximumPoolSize());
            assertEquals(5, primary.getMinimumIdle());
        }
    }
}
