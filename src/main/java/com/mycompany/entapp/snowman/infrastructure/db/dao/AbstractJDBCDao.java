/*
 * |-------------------------------------------------
 * | Copyright © 2017 Colin But. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.db.dao;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.SQLException;

public abstract class AbstractJDBCDao {

    private static final Logger LOG = LoggerFactory.getLogger(AbstractJDBCDao.class);

    private static HikariDataSource dataSource;
    private static final ObjectMapper objectMapper = new ObjectMapper();

    // Environment variables for cloud-native configuration
    private static final String DATABASE_HOST = System.getenv().getOrDefault("DB_HOST", "localhost");
    private static final String DATABASE_PORT = System.getenv().getOrDefault("DB_PORT", "3306");
    private static final String DATABASE = System.getenv().getOrDefault("DB_NAME", "snowman");
    private static final String AWS_SECRET_NAME = System.getenv().getOrDefault("DB_SECRET_NAME", "snowman/db/credentials");
    private static final String AWS_REGION = System.getenv().getOrDefault("AWS_REGION", "us-east-1");

    static {
        initializeDataSource();
    }

    private static void initializeDataSource() {
        try {
            // Retrieve credentials from AWS Secrets Manager
            DatabaseCredentials credentials = getCredentialsFromSecretsManager();

            String DATABASE_CONNECTION_URL = "jdbc:mysql://" + DATABASE_HOST + ":" + DATABASE_PORT + "/" + DATABASE;

            // Configure HikariCP connection pool
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(DATABASE_CONNECTION_URL);
            config.setUsername(credentials.getUsername());
            config.setPassword(credentials.getPassword());
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");

            // Connection pool settings optimized for cloud environments
            config.setMaximumPoolSize(Integer.parseInt(System.getenv().getOrDefault("DB_POOL_SIZE", "10")));
            config.setMinimumIdle(Integer.parseInt(System.getenv().getOrDefault("DB_MIN_IDLE", "2")));
            config.setConnectionTimeout(Long.parseLong(System.getenv().getOrDefault("DB_CONNECTION_TIMEOUT", "30000"))); // 30 seconds
            config.setIdleTimeout(Long.parseLong(System.getenv().getOrDefault("DB_IDLE_TIMEOUT", "600000"))); // 10 minutes
            config.setMaxLifetime(Long.parseLong(System.getenv().getOrDefault("DB_MAX_LIFETIME", "1800000"))); // 30 minutes
            config.setLeakDetectionThreshold(Long.parseLong(System.getenv().getOrDefault("DB_LEAK_DETECTION", "60000"))); // 60 seconds

            // Additional settings for cloud reliability
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
            config.addDataSourceProperty("useServerPrepStmts", "true");

            dataSource = new HikariDataSource(config);
            LOG.info("HikariCP DataSource initialized successfully with AWS Secrets Manager credentials");

        } catch (Exception e) {
            LOG.error("Failed to initialize HikariCP DataSource: {}", e.getMessage(), e);
            throw new RuntimeException("Database initialization failed", e);
        }
    }

    private static DatabaseCredentials getCredentialsFromSecretsManager() {
        try {
            // Check if running in local development mode
            String localMode = System.getenv().getOrDefault("LOCAL_DEV_MODE", "false");
            if ("true".equalsIgnoreCase(localMode)) {
                LOG.warn("Running in LOCAL_DEV_MODE - using environment variables for credentials");
                return new DatabaseCredentials(
                    System.getenv().getOrDefault("DB_USERNAME", "username"),
                    System.getenv().getOrDefault("DB_PASSWORD", "password")
                );
            }

            // Retrieve from AWS Secrets Manager
            SecretsManagerClient client = SecretsManagerClient.builder()
                .region(software.amazon.awssdk.regions.Region.of(AWS_REGION))
                .build();

            GetSecretValueRequest getSecretValueRequest = GetSecretValueRequest.builder()
                .secretId(AWS_SECRET_NAME)
                .build();

            GetSecretValueResponse getSecretValueResponse = client.getSecretValue(getSecretValueRequest);
            String secret = getSecretValueResponse.secretString();

            // Parse JSON secret
            JsonNode secretJson = objectMapper.readTree(secret);
            String username = secretJson.get("username").asText();
            String password = secretJson.get("password").asText();

            client.close();

            LOG.info("Successfully retrieved database credentials from AWS Secrets Manager");
            return new DatabaseCredentials(username, password);

        } catch (Exception e) {
            LOG.error("Failed to retrieve credentials from AWS Secrets Manager: {}", e.getMessage(), e);
            // Fallback to environment variables in case of Secrets Manager failure
            LOG.warn("Falling back to environment variables for database credentials");
            return new DatabaseCredentials(
                System.getenv().getOrDefault("DB_USERNAME", "username"),
                System.getenv().getOrDefault("DB_PASSWORD", "password")
            );
        }
    }

    protected void setupDBDriver() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            LOG.error("MySQL JDBC Driver not found: {}", e.getMessage(), e);
            throw new RuntimeException("Database driver initialization failed", e);
        }
    }

    protected Connection getConnection() {
        Connection connection = null;
        try {
            if (dataSource == null) {
                initializeDataSource();
            }
            connection = dataSource.getConnection();
        } catch (SQLException e) {
            LOG.error("Failed to get database connection: {}", e.getMessage(), e);
            throw new RuntimeException("Database connection failed", e);
        }

        return connection;
    }

    // Helper class to hold database credentials
    private static class DatabaseCredentials {
        private final String username;
        private final String password;

        public DatabaseCredentials(String username, String password) {
            this.username = username;
            this.password = password;
        }

        public String getUsername() {
            return username;
        }

        public String getPassword() {
            return password;
        }
    }
}
