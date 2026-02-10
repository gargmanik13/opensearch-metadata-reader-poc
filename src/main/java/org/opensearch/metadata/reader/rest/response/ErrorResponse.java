/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Error Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;

/**
 * Structured error response implementing ToXContentObject.
 * Serializes as: {"error": {"type": "...", "reason": "..."}, "status": N}
 * 
 * This ensures error responses are formatted consistently with the requested
 * output format (JSON, YAML, table) through the OutputFormatter.
 */
public class ErrorResponse implements ToXContentObject {

    private final int status;
    private final String type;
    private final String reason;

    /**
     * Creates a new error response.
     *
     * @param status the HTTP status code (e.g., 404, 500)
     * @param type   the error type identifier (e.g., "index_not_found_exception")
     * @param reason the human-readable error message
     */
    public ErrorResponse(int status, String type, String reason) {
        this.status = status;
        this.type = type;
        this.reason = reason;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.startObject("error");
        builder.field("type", type);
        builder.field("reason", reason);
        builder.endObject();
        builder.field("status", status);
        builder.endObject();
        return builder;
    }

    /**
     * Returns the HTTP status code for this error.
     * Used by the server to set the appropriate HTTP response status.
     *
     * @return the HTTP status code
     */
    public int getStatus() {
        return status;
    }

    /**
     * Returns the error type identifier.
     *
     * @return the error type
     */
    public String getType() {
        return type;
    }

    /**
     * Returns the error reason/message.
     *
     * @return the error reason
     */
    public String getReason() {
        return reason;
    }
}
