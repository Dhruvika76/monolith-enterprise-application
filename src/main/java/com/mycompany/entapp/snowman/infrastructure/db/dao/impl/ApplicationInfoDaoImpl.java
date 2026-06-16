/*
 * |-------------------------------------------------
 * | Copyright © 2017 Colin But. All rights reserved.
 * | Modified for AWS cloud compatibility
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.db.dao.impl;

import com.mycompany.entapp.snowman.infrastructure.db.dao.AbstractJDBCDao;
import com.mycompany.entapp.snowman.infrastructure.db.dao.ApplicationInfoDao;
import com.mycompany.entapp.snowman.domain.model.AppInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ApplicationInfoDaoImpl extends AbstractJDBCDao implements ApplicationInfoDao {

    private static final Logger LOG = LoggerFactory.getLogger(ApplicationInfoDaoImpl.class);

    private static final String SELECT_FROM_APP_INFO_QUERY = "SELECT * FROM app_info";

    // Connection timeout in seconds (cloud-native pattern)
    private static final int QUERY_TIMEOUT = Integer.parseInt(
        System.getenv().getOrDefault("DB_QUERY_TIMEOUT_SECONDS", "30")
    );

    @Override
    public List<AppInfo> loadApplicationInfos() {

        LOG.info("Loading Application Infos from the database...");

        List<AppInfo> appInfos = new ArrayList<>();

        setupDBDriver();

        // Use try-with-resources for automatic resource management (prevents resource leaks)
        try (Connection connection = getConnection();
             Statement stmt = connection.createStatement()) {

            // Set query timeout to prevent indefinite hangs in cloud environments
            stmt.setQueryTimeout(QUERY_TIMEOUT);

            try (ResultSet rs = stmt.executeQuery(SELECT_FROM_APP_INFO_QUERY)) {
                while(rs.next()) {
                    AppInfo appInfo = new AppInfo();
                    appInfo.setId(rs.getInt("id"));
                    appInfo.setVersion(rs.getString("version"));
                    appInfos.add(appInfo);
                }
            }

            LOG.info("Successfully loaded {} application info records", appInfos.size());

        } catch (SQLException e) {
            LOG.error("Failed to load application infos: {}", e.getMessage(), e);
            throw new RuntimeException("Database query failed", e);
        }

        return appInfos;
    }
}
