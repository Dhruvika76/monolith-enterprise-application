/*
 * |-------------------------------------------------
 * | Copyright © 2017 Colin But. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.db.dao;

import com.mycompany.entapp.snowman.infrastructure.aws.SecretsManagerUtil;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.SQLException;

public abstract class AbstractJDBCDao {

    private static final Logger LOG = LoggerFactory.getLogger(AbstractJDBCDao.class);

    private static HikariDataSource dataSource;
    private static final Object lock = new Object();

    /**
     * Initialize HikariCP connection pool with AWS Secrets Manager integration
     */
    protected void setupDBDriver() {
        if (dataSource == null) {
            synchronized (lock) {
                if (dataSource == null) {
                    try {
                        // Get AWS region from environment variable
                        String awsRegion = System.getenv("AWS_REGION");
                        if (awsRegion == null) {
                            awsRegion = System.getProperty("aws.region", "us-east-1");
                        }

                        // Get secret name from environment variable
                        String secretName = System.getenv("AWS_SECRET_NAME");
                        if (secretName == null) {
                            secretName = System.getProperty("aws.secretsmanager.secret.name", "snowman/db/credentials");
                        }

                        // Retrieve credentials from AWS Secrets Manager
                        SecretsManagerUtil secretsManager = new SecretsManagerUtil(awsRegion);
                        SecretsManagerUtil.DatabaseCredentials credentials = secretsManager.getDatabaseCredentials(secretName);
                        secretsManager.close();

                        // Fallback to environment variables if Secrets Manager fails
                        String dbUrl = credentials.getUrl();
                        String dbUsername = credentials.getUsername();
                        String dbPassword = credentials.getPassword();

                        if (dbUrl == null || dbUrl.isEmpty()) {
                            dbUrl = System.getenv("DB_URL");
                            if (dbUrl == null) {
                                String host = System.getenv("DB_HOST");
                                String port = System.getenv("DB_PORT");
                                String database = System.getenv("DB_NAME");
                                if (host == null) host = "localhost";
                                if (port == null) port = "3306";
                                if (database == null) database = "snowman";
                                dbUrl = "jdbc:mysql://" + host + ":" + port + "/" + database;
                            }
                        }

                        if (dbUsername == null || dbUsername.isEmpty()) {
                            dbUsername = System.getenv("DB_USERNAME");
                            if (dbUsername == null) dbUsername = "username";
                        }

                        if (dbPassword == null || dbPassword.isEmpty()) {
                            dbPassword = System.getenv("DB_PASSWORD");
                            if (dbPassword == null) dbPassword = "password";
                        }

                        // Configure HikariCP
                        HikariConfig config = new HikariConfig();
                        config.setJdbcUrl(dbUrl);
                        config.setUsername(dbUsername);
                        config.setPassword(dbPassword);
                        config.setDriverClassName("com.mysql.cj.jdbc.Driver");

                        // Connection pool settings with timeouts
                        config.setConnectionTimeout(getEnvAsLong("HIKARI_CONNECTION_TIMEOUT", 30000L));
                        config.setMaximumPoolSize(getEnvAsInt("HIKARI_MAX_POOL_SIZE", 10));
                        config.setMinimumIdle(getEnvAsInt("HIKARI_MIN_IDLE", 5));
                        config.setIdleTimeout(getEnvAsLong("HIKARI_IDLE_TIMEOUT", 600000L));
                        config.setMaxLifetime(getEnvAsLong("HIKARI_MAX_LIFETIME", 1800000L));
                        config.setConnectionTestQuery("SELECT 1");

                        dataSource = new HikariDataSource(config);
                        LOG.info("HikariCP connection pool initialized successfully");
                    } catch (Exception e) {
                        LOG.error("Failed to initialize HikariCP connection pool", e);
                        throw new RuntimeException("Database connection pool initialization failed", e);
                    }
                }
            }
        }
    }

    /**
     * Get database connection from HikariCP pool
     */
    protected Connection getConnection() {
        if (dataSource == null) {
            setupDBDriver();
        }
        
        Connection connection = null;
        try {
            connection = dataSource.getConnection();
        } catch (SQLException e) {
            LOG.error("Failed to get connection from pool", e);
        }

        return connection;
    }

    /**
     * Shutdown the connection pool (call on application shutdown)
     */
    public static void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            LOG.info("HikariCP connection pool closed");
        }
    }

    private static int getEnvAsInt(String key, int defaultValue) {
        String value = System.getenv(key);
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                LOG.warn("Invalid integer value for {}: {}, using default: {}", key, value, defaultValue);
            }
        }
        return defaultValue;
    }

    private static long getEnvAsLong(String key, long defaultValue) {
        String value = System.getenv(key);
        if (value != null) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                LOG.warn("Invalid long value for {}: {}, using default: {}", key, value, defaultValue);
            }
        }
        return defaultValue;
    }
}
