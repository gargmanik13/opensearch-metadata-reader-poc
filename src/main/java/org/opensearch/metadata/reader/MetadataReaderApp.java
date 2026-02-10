/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader;

import org.opensearch.metadata.reader.service.MetadataReaderService;
import org.opensearch.metadata.reader.rest.MetadataReaderServer;
import org.opensearch.metadata.reader.rest.format.OutputFormatter;
import org.opensearch.metadata.reader.rest.handler.HealthHandler;
import org.opensearch.metadata.reader.rest.handler.IndexMetadataHandler;
import org.opensearch.metadata.reader.rest.handler.RestHandler;

import java.util.List;

/**
 * Main entry point for the OpenSearch Metadata Reader.
 * <p>
 * Starts the REST server with configuration from system properties or environment variables.
 * <p>
 * Configuration:
 * <ul>
 *   <li>{@code -Dserver.port=8080} or {@code SERVER_PORT=8080}</li>
 *   <li>{@code -Daws.region=us-east-1} or {@code AWS_REGION=us-east-1}</li>
 *   <li>{@code -Ds3.endpoint=http://...} or {@code S3_ENDPOINT=http://...}</li>
 *   <li>{@code -Ds3.bucket=bucket-name} or {@code S3_BUCKET=bucket-name}</li>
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
        String region = getConfig("aws.region", "AWS_REGION");
        String endpoint = getConfig("s3.endpoint", "S3_ENDPOINT");
        String s3Bucket = getConfig("s3.bucket", "S3_BUCKET");

        // Create shared services
        MetadataReaderService metadataService = new MetadataReaderService();
        OutputFormatter formatter = new OutputFormatter();

        // Create handlers
        List<RestHandler> handlers = List.of(
            new HealthHandler(s3Bucket),
            new IndexMetadataHandler(metadataService, region, endpoint)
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
