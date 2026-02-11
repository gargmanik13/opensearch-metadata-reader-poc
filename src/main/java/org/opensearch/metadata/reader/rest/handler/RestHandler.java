/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - REST Handler Interface
 */

package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import java.util.List;

/**
 * Base interface for REST endpoint handlers.
 * <p>
 * Implementations declare routes and produce {@link ToXContentObject} responses.
 * Follows OpenSearch's REST handler pattern where each handler declares the routes
 * it serves and handles requests by returning serializable response objects.
 */
public interface RestHandler {

    /**
     * Route definition: HTTP method + path pattern (e.g., "/{index}/_aliases").
     * 
     * @param method the HTTP method (GET, POST, PUT, DELETE, etc.)
     * @param path the URL path pattern, which may include path parameters like {index}
     */
    record Route(String method, String path) {}

    /**
     * Returns the routes this handler serves.
     * 
     * Each route defines an HTTP method and path pattern that this handler
     * can process. The server will register these routes and dispatch matching
     * requests to this handler's handleRequest method.
     * 
     * @return a list of routes this handler serves
     */
    List<Route> routes();

    /**
     * Handles the request and returns a serializable response.
     *
     * @param ctx the Javalin context containing request information
     * @return a ToXContentObject that will be serialized to the response body
     * @throws Exception if an error occurs during request processing
     */
    ToXContentObject handleRequest(Context ctx) throws Exception;

    /**
     * Resolves a query parameter with a fallback default value.
     */
    default String resolveParam(Context ctx, String name, String defaultValue) {
        String value = ctx.queryParam(name);
        return (value != null && !value.isBlank()) ? value : defaultValue;
    }
}
