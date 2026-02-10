/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Health Handler
 */

package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.metadata.reader.rest.response.HealthResponse;
import org.opensearch.metadata.reader.rest.response.HealthResponse.StorageBackendInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * REST handler for service-level health endpoint.
 * <p>
 * Registered routes:
 * <ul>
 *   <li>GET /_health - Service health information</li>
 * </ul>
 * <p>
 * This handler returns service-level health information, not cluster-level health,
 * since this is a standalone metadata reader application.
 * <p>
 * Requirements: 5.1, 5.2
 */
public class HealthHandler implements RestHandler {

    private static final String SERVICE_VERSION = "1.0.0";
    
    private final long serviceStartTime;
    private final String s3BucketName;

    /**
     * Creates a new HealthHandler.
     * 
     * @param serviceStartTime the timestamp when the service started (System.currentTimeMillis())
     * @param s3BucketName the S3 bucket name if configured, or null if not using S3
     */
    public HealthHandler(long serviceStartTime, String s3BucketName) {
        this.serviceStartTime = serviceStartTime;
        this.s3BucketName = s3BucketName;
    }

    /**
     * Creates a new HealthHandler with the current time as the start time.
     * 
     * @param s3BucketName the S3 bucket name if configured, or null if not using S3
     */
    public HealthHandler(String s3BucketName) {
        this(System.currentTimeMillis(), s3BucketName);
    }

    @Override
    public List<Route> routes() {
        return List.of(
            new Route("GET", "/_health")
        );
    }

    @Override
    public ToXContentObject handleRequest(Context ctx) throws Exception {
        long uptimeMillis = System.currentTimeMillis() - serviceStartTime;
        
        List<StorageBackendInfo> storageBackends = buildStorageBackendInfo();
        
        String status = determineOverallStatus(storageBackends);
        
        return new HealthResponse(status, SERVICE_VERSION, uptimeMillis, storageBackends);
    }

    /**
     * Builds the list of storage backend health information.
     * 
     * @return the list of storage backend info
     */
    private List<StorageBackendInfo> buildStorageBackendInfo() {
        List<StorageBackendInfo> backends = new ArrayList<>();
        
        if (s3BucketName != null && !s3BucketName.isBlank()) {
            // S3 is configured
            backends.add(new StorageBackendInfo(
                "s3",
                "healthy",
                "Configured bucket: " + s3BucketName
            ));
        } else {
            // No S3 configured, assume local/file-based storage
            backends.add(new StorageBackendInfo(
                "local",
                "healthy",
                "Local file system storage"
            ));
        }
        
        return backends;
    }

    /**
     * Determines the overall service health status based on storage backend statuses.
     * 
     * @param storageBackends the list of storage backend info
     * @return "healthy" if all backends are healthy, "degraded" if some are unhealthy, "unhealthy" if all are unhealthy
     */
    private String determineOverallStatus(List<StorageBackendInfo> storageBackends) {
        if (storageBackends == null || storageBackends.isEmpty()) {
            return "healthy";
        }
        
        long healthyCount = storageBackends.stream()
            .filter(b -> "healthy".equals(b.status()))
            .count();
        
        if (healthyCount == storageBackends.size()) {
            return "healthy";
        } else if (healthyCount > 0) {
            return "degraded";
        } else {
            return "unhealthy";
        }
    }

    /**
     * Returns the service start time.
     * 
     * @return the service start time in milliseconds since epoch
     */
    public long getServiceStartTime() {
        return serviceStartTime;
    }

    /**
     * Returns the configured S3 bucket name.
     * 
     * @return the S3 bucket name, or null if not configured
     */
    public String getS3BucketName() {
        return s3BucketName;
    }
}
