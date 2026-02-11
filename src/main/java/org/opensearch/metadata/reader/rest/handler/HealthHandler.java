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
 */
public class HealthHandler implements RestHandler {

    private static final String SERVICE_VERSION = "1.0.0";
    
    private final long serviceStartTime;
    private final String remoteStore;

    /**
     * Creates a new HealthHandler.
     * 
     * @param serviceStartTime the timestamp when the service started (System.currentTimeMillis())
     * @param remoteStore the remote store URI if configured, or null
     */
    public HealthHandler(long serviceStartTime, String remoteStore) {
        this.serviceStartTime = serviceStartTime;
        this.remoteStore = remoteStore;
    }

    /**
     * Creates a new HealthHandler with the current time as the start time.
     * 
     * @param remoteStore the remote store URI if configured, or null
     */
    public HealthHandler(String remoteStore) {
        this(System.currentTimeMillis(), remoteStore);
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

        String scheme = "none";
        String details = "No remote store configured";
        if (remoteStore != null && !remoteStore.isBlank()) {
            scheme = remoteStore.contains("://") ? remoteStore.substring(0, remoteStore.indexOf("://")) : "unknown";
            details = "Configured remote store: " + remoteStore;
        }

        List<StorageBackendInfo> backends = List.of(new StorageBackendInfo(scheme, "healthy", details));
        return new HealthResponse("healthy", SERVICE_VERSION, uptimeMillis, backends);
    }
}
