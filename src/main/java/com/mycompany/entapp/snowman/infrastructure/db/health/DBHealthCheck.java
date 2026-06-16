/*
 * |-------------------------------------------------
 * | Copyright © 2018 Colin But. All rights reserved.
 * | Modified for AWS cloud compatibility
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.db.health;

import com.mycompany.entapp.snowman.infrastructure.db.dao.AbstractJDBCDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@Component
public class DBHealthCheck extends AbstractJDBCDao {

    private static final Logger LOG = LoggerFactory.getLogger(DBHealthCheck.class);

    private static final String SELECT_MIN_1_FROM_APP_INFO = "SELECT min(1) from app_info";

    // Health check timeout in seconds (cloud-native pattern)
    private static final int HEALTH_CHECK_TIMEOUT = Integer.parseInt(
        System.getenv().getOrDefault("HEALTH_CHECK_TIMEOUT_SECONDS", "5")
    );

    public boolean getDBStatus() {
        setupDBDriver();

        // Use try-with-resources for automatic resource management (prevents resource leaks)
        try (Connection connection = getConnection();
             Statement stmt = connection.createStatement()) {

            // Set query timeout to prevent indefinite hangs in cloud health checks
            stmt.setQueryTimeout(HEALTH_CHECK_TIMEOUT);

            try (ResultSet rs = stmt.executeQuery(SELECT_MIN_1_FROM_APP_INFO)) {
                if (rs.first()) {
                    LOG.debug("Database health check passed");
                    return true;
                }
            }

        } catch (SQLException e) {
            LOG.error("Database health check failed: {}", e.getMessage(), e);
        }

        return false;
    }
}
