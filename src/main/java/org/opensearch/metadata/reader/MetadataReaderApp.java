/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Application Entry Point
 */

package org.opensearch.metadata.reader;

import org.opensearch.metadata.reader.compress.SimpleDeflateCompressor;
import org.opensearch.metadata.reader.remote.manifest.ManifestDiscoveryService;
import org.opensearch.metadata.reader.rest.MetadataReaderServer;
import org.opensearch.metadata.reader.rest.format.OutputFormatter;
import org.opensearch.metadata.reader.rest.handler.HealthHandler;
import org.opensearch.metadata.reader.rest.handler.IndexMetadataHandler;
import org.opensearch.metadata.reader.rest.handler.ListIndicesHandler;
import org.opensearch.metadata.reader.rest.handler.RestHandler;
import org.opensearch.metadata.reader.service.MetadataReaderService;

import java.util.List;

/**
 * Application entry point for the OpenSearch Metadata Reader.
 * <p>
 * Configuration (system property / env var / default):
 * <ul>
 *   <li>{@code remote.store} / {@code REMOTE_STORE} — remote store URI (e.g., s3://my-bucket)</li>
 *   <li>{@code aws.region} / {@code AWS_REGION} — AWS region</li>
 *   <li>{@code server.port} / {@code SERVER_PORT} — HTTP port (default: 8080)</li>
 * </ul>
 */
public class MetadataReaderApp {

    private static final int DEFAULT_PORT = 8080;

    /**
     * Application entry point.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        int port = getConfigInt("server.port", "SERVER_PORT", DEFAULT_PORT);
        String remoteStore = getConfig("remote.store", "REMOTE_STORE");
        String region = getConfig("aws.region", "AWS_REGION");

        // Create shared services
        MetadataReaderService metadataService = new MetadataReaderService();
        ManifestDiscoveryService discoveryService = new ManifestDiscoveryService(new SimpleDeflateCompressor());
        OutputFormatter formatter = new OutputFormatter();

        // Create handlers
        List<RestHandler> handlers = List.of(
            new HealthHandler(remoteStore),
            new ListIndicesHandler(discoveryService, remoteStore, region),
            new IndexMetadataHandler(metadataService, discoveryService, remoteStore, region)
        );

        // Create and start server
        MetadataReaderServer server = new MetadataReaderServer(port, handlers, formatter);
        server.start();

        System.out.println("Metadata Reader started on port " + server.port());
    }

    /**
     * Resolves a configuration value from system property first, then environment variable.
     *
     * @param sysProp the system property name
     * @param envVar  the environment variable name
     * @return the resolved value, or {@code null} if neither is set
     */
    static String getConfig(String sysProp, String envVar) {
        String value = System.getProperty(sysProp);
        if (value != null && !value.isEmpty()) return value;
        return System.getenv(envVar);
    }

    /**
     * Resolves an integer configuration value with a safe fallback default.
     *
     * @param sysProp      the system property name
     * @param envVar       the environment variable name
     * @param defaultValue the default value if not configured or not a valid integer
     * @return the resolved integer value
     */
    static int getConfigInt(String sysProp, String envVar, int defaultValue) {
        String value = getConfig(sysProp, envVar);
        if (value == null || value.isEmpty()) return defaultValue;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
