/*
 * |-------------------------------------------------
 * | Copyright © 2017 Colin But. All rights reserved.
 * | Modified for AWS cloud compatibility
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman;

import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.webapp.WebAppContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class EnterpriseApplication {

    private static final Logger LOG = LoggerFactory.getLogger(EnterpriseApplication.class);

    // Use environment variable for port configuration (cloud-native pattern)
    private static final int DEFAULT_PORT = 8090;

    // Bounded thread pool for cloud environments with resource limits
    private static final int THREAD_POOL_SIZE = Integer.parseInt(
        System.getenv().getOrDefault("APP_THREAD_POOL_SIZE", "10")
    );
    private static final ExecutorService executorService = Executors.newFixedThreadPool(THREAD_POOL_SIZE);

    private EnterpriseApplication() {
    }

    public static void main(String[] args) throws Exception {

        final Server server = new Server();

        final ServerConnector serverConnector = new ServerConnector(server);

        // Use environment variable for port (AWS ECS/EKS/Elastic Beanstalk compatible)
        serverConnector.setPort(resolvePort());

        server.setConnectors(new Connector[]{serverConnector});

        WebAppContext webAppContext = new WebAppContext();
        webAppContext.setDescriptor(getResource("webapp/WEB-INF/web.xml"));
        webAppContext.setResourceBase(getResource("webapp"));
        webAppContext.setContextPath("/");
        webAppContext.setParentLoaderPriority(true);

        server.setHandler(webAppContext);
        server.start();

        LOG.info("Enterprise Application started on port: {}", serverConnector.getPort());

        // Use bounded ExecutorService instead of creating unbounded threads
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                LOG.info("Shutdown hook triggered - gracefully stopping application");
                
                // Shutdown executor service gracefully
                executorService.shutdown();
                try {
                    if (!executorService.awaitTermination(30, TimeUnit.SECONDS)) {
                        executorService.shutdownNow();
                        LOG.warn("Executor service did not terminate gracefully, forcing shutdown");
                    }
                } catch (InterruptedException e) {
                    executorService.shutdownNow();
                    Thread.currentThread().interrupt();
                }

                if (server.isStarted()) {
                    server.setStopAtShutdown(true);

                    try {
                        server.stop();
                        LOG.info("Server stopped successfully");
                    } catch (Exception e) {
                        LOG.error("Error stopping server: {}", e.getMessage(), e);
                        throw new RuntimeException(e);
                    }
                }
            }
        }));

        server.join();

    }

    private static String getResource(String resourceName) {
        URL resourceURL = EnterpriseApplication.class.getClassLoader().getResource(resourceName);
        if (resourceURL == null) {
            throw new RuntimeException("Unable to fetch specified resource: " + resourceName);
        }
        return resourceURL.toString();
    }

    private static int resolvePort() {
        // Priority: PORT env var (AWS standard) > port system property > default
        String portEnv = System.getenv("PORT");
        if (portEnv != null && !portEnv.isEmpty()) {
            try {
                int port = Integer.parseInt(portEnv);
                LOG.info("Using PORT from environment variable: {}", port);
                return port;
            } catch (NumberFormatException ex) {
                LOG.warn("Invalid PORT environment variable: {}, falling back to system property", portEnv);
            }
        }

        try {
            String portProp = System.getProperty("port");
            if (portProp != null) {
                int port = Integer.parseInt(portProp);
                LOG.info("Using port from system property: {}", port);
                return port;
            }
        } catch (NumberFormatException ex) {
            LOG.warn("Invalid port system property, using default: {}", DEFAULT_PORT);
        }

        LOG.info("Using default port: {}", DEFAULT_PORT);
        return DEFAULT_PORT;
    }

    /**
     * Get the bounded executor service for application tasks
     * Use this instead of creating new threads directly
     */
    public static ExecutorService getExecutorService() {
        return executorService;
    }
}
