/*
 * |-------------------------------------------------
 * | Copyright © 2024 Cloud Migration. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.aws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;

import java.util.HashMap;
import java.util.Map;

/**
 * Utility class for retrieving secrets from AWS Secrets Manager
 */
public class SecretsManagerUtil {

    private static final Logger LOG = LoggerFactory.getLogger(SecretsManagerUtil.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    
    private SecretsManagerClient secretsClient;
    private String region;

    public SecretsManagerUtil(String region) {
        this.region = region;
        this.secretsClient = SecretsManagerClient.builder()
                .region(Region.of(region))
                .build();
    }

    /**
     * Retrieve secret from AWS Secrets Manager
     * @param secretName The name of the secret
     * @return Map containing secret key-value pairs
     */
    public Map<String, String> getSecret(String secretName) {
        Map<String, String> secretMap = new HashMap<>();
        
        try {
            GetSecretValueRequest getSecretValueRequest = GetSecretValueRequest.builder()
                    .secretId(secretName)
                    .build();

            GetSecretValueResponse getSecretValueResponse = secretsClient.getSecretValue(getSecretValueRequest);
            String secret = getSecretValueResponse.secretString();
            
            if (secret != null) {
                JsonNode secretJson = objectMapper.readTree(secret);
                secretJson.fields().forEachRemaining(entry -> 
                    secretMap.put(entry.getKey(), entry.getValue().asText())
                );
            }
            
            LOG.info("Successfully retrieved secret: {}", secretName);
        } catch (Exception e) {
            LOG.error("Error retrieving secret from AWS Secrets Manager: {}", secretName, e);
            // Return empty map on error - application should handle missing credentials
        }
        
        return secretMap;
    }

    /**
     * Get database credentials from AWS Secrets Manager
     * @param secretName The name of the database secret
     * @return DatabaseCredentials object
     */
    public DatabaseCredentials getDatabaseCredentials(String secretName) {
        Map<String, String> secretMap = getSecret(secretName);
        
        DatabaseCredentials credentials = new DatabaseCredentials();
        credentials.setUrl(secretMap.getOrDefault("url", ""));
        credentials.setUsername(secretMap.getOrDefault("username", ""));
        credentials.setPassword(secretMap.getOrDefault("password", ""));
        credentials.setHost(secretMap.getOrDefault("host", "localhost"));
        credentials.setPort(secretMap.getOrDefault("port", "3306"));
        credentials.setDatabase(secretMap.getOrDefault("database", "snowman"));
        
        return credentials;
    }

    public void close() {
        if (secretsClient != null) {
            secretsClient.close();
        }
    }

    /**
     * Inner class to hold database credentials
     */
    public static class DatabaseCredentials {
        private String url;
        private String username;
        private String password;
        private String host;
        private String port;
        private String database;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public String getPort() {
            return port;
        }

        public void setPort(String port) {
            this.port = port;
        }

        public String getDatabase() {
            return database;
        }

        public void setDatabase(String database) {
            this.database = database;
        }
    }
}
