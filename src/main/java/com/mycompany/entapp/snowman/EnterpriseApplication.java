/*
 * |-------------------------------------------------
 * | Copyright © 2017 Colin But. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman;

import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.webapp.WebAppContext;

import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class EnterpriseApplication {

    private static final int DEFAULT_PORT = 8090;
    private static ExecutorService shutdownExecutor;

    private EnterpriseApplication() {
    }

    public static void main(String[] args) throws Exception {

        final Server server = new Server();

        final ServerConnector serverConnector = new ServerConnector(server);

        serverConnector.setPort(resolvePort());

        server.setConnectors(new Connector[]{serverConnector});

        WebAppContext webAppContext = new WebAppContext();
        webAppContext.setDescriptor(getResource("webapp/WEB-INF/web.xml"));
        webAppContext.setResourceBase(getResource("webapp"));
        webAppContext.setContextPath("/");
        webAppContext.setParentLoaderPriority(true);

        server.setHandler(webAppContext);
        server.start();

        // Use bounded ExecutorService instead of unbounded thread creation
        shutdownExecutor = Executors.newSingleThreadExecutor();
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                if (server.isStarted()) {
                    server.setStopAtShutdown(true);

                    try {
                        server.stop();
                        
                        // Shutdown the executor service gracefully
                        if (shutdownExecutor != null) {
                            shutdownExecutor.shutdown();
                            try {
                                if (!shutdownExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                                    shutdownExecutor.shutdownNow();
                                }
                            } catch (InterruptedException e) {
                                shutdownExecutor.shutdownNow();
                                Thread.currentThread().interrupt();
                            }
                        }
                    } catch (Exception e) {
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

    /**
     * Resolve port from environment variables with fallback to system property
     * Supports cloud-native port configuration
     */
    private static int resolvePort() {
        // First try SERVER_PORT environment variable (cloud-native)
        String portEnv = System.getenv("SERVER_PORT");
        if (portEnv != null) {
            try {
                return Integer.parseInt(portEnv);
            } catch (NumberFormatException ex) {
                // Fall through to next option
            }
        }
        
        // Then try PORT environment variable (common in cloud platforms)
        portEnv = System.getenv("PORT");
        if (portEnv != null) {
            try {
                return Integer.parseInt(portEnv);
            } catch (NumberFormatException ex) {
                // Fall through to next option
            }
        }
        
        // Finally try system property
        try {
            return Integer.parseInt(System.getProperty("port"));
        } catch (NumberFormatException ex) {
            return DEFAULT_PORT;
        }
    }
}
