/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Health Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;
import java.util.List;

/**
 * Response object for GET /_health endpoint.
 * Implements ToXContentObject to serialize service-level health information.
 * <p>
 * Serializes as:
 * <pre>
 * {
 *   "status": "healthy",
 *   "version": "1.0.0",
 *   "uptime_millis": 123456,
 *   "storage_backends": [
 *     {
 *       "type": "s3",
 *       "status": "healthy",
 *       "details": "Configured remote store: s3://my-bucket"
 *     }
 *   ]
 * }
 * </pre>
 * <p>
 * Null or empty optional fields are omitted from the output rather than including null values.
 */
public class HealthResponse implements ToXContentObject {

    private final String status;
    private final String version;
    private final long uptimeMillis;
    private final List<StorageBackendInfo> storageBackends;

    /**
     * Creates a new HealthResponse.
     *
     * @param status          the overall service health status (e.g., "healthy", "degraded", "unhealthy")
     * @param version         the service version string
     * @param uptimeMillis    the service uptime in milliseconds
     * @param storageBackends the list of storage backend health information
     */
    public HealthResponse(String status, String version, long uptimeMillis, List<StorageBackendInfo> storageBackends) {
        this.status = status;
        this.version = version;
        this.uptimeMillis = uptimeMillis;
        this.storageBackends = storageBackends;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        
        // Always include status
        builder.field("status", status);
        
        // Include version if not null
        if (version != null) {
            builder.field("version", version);
        }
        
        // Always include uptime
        builder.field("uptime_millis", uptimeMillis);
        
        // Include storage backends if not null or empty
        if (storageBackends != null && !storageBackends.isEmpty()) {
            builder.startArray("storage_backends");
            for (StorageBackendInfo backend : storageBackends) {
                builder.startObject();
                builder.field("type", backend.type());
                builder.field("status", backend.status());
                if (backend.details() != null) {
                    builder.field("details", backend.details());
                }
                builder.endObject();
            }
            builder.endArray();
        }
        
        builder.endObject();
        return builder;
    }

    /**
     * Returns the overall service health status.
     *
     * @return the health status (e.g., "healthy", "degraded", "unhealthy")
     */
    public String getStatus() {
        return status;
    }

    /**
     * Returns the service version.
     *
     * @return the version string
     */
    public String getVersion() {
        return version;
    }

    /**
     * Returns the service uptime in milliseconds.
     *
     * @return the uptime in milliseconds
     */
    public long getUptimeMillis() {
        return uptimeMillis;
    }

    /**
     * Returns the list of storage backend health information.
     *
     * @return the storage backends list, may be null or empty
     */
    public List<StorageBackendInfo> getStorageBackends() {
        return storageBackends;
    }

    /**
     * Information about a storage backend's health status.
     *
     * @param type    the type of the storage backend (e.g., "s3", "gcs", "local")
     * @param status  the health status of the backend (e.g., "healthy", "degraded", "unhealthy")
     * @param details optional details about the backend status
     */
    public record StorageBackendInfo(String type, String status, String details) {
        
        /**
         * Creates a StorageBackendInfo with no details.
         *
         * @param type   the type of the storage backend
         * @param status the health status of the backend
         */
        public StorageBackendInfo(String type, String status) {
            this(type, status, null);
        }
    }
}
