package com.lifora.api;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Guards the dashboard against query regressions. The dashboard aggregates many modules, so every
 * extra full-table load or duplicated repository call multiplies across users and grows with data.
 */
class DashboardQueryCountIntegrationTest extends IntegrationTestSupport {

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    void dashboardIssuesABoundedNumberOfQueries() throws Exception {
        TestUser user = register("dashboard-queries");
        // Warm the session so JWT authentication and preference lookups are not counted as first-use work.
        mockMvc.perform(get("/api/v1/dashboard").cookie(user.cookie()).header("X-Forwarded-For", "10.40.1.1"))
                .andExpect(status().isOk());

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        mockMvc.perform(get("/api/v1/dashboard").cookie(user.cookie()).header("X-Forwarded-For", "10.40.1.1"))
                .andExpect(status().isOk());

        long queries = stats.getPrepareStatementCount();
        System.out.println("DASHBOARD_QUERY_COUNT=" + queries);
        assertTrue(queries <= 56, "Dashboard issued " + queries + " SQL statements; optimize duplicate or unbounded loads (limit 56)");
    }
}
