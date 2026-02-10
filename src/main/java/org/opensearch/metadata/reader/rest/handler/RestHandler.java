package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import java.util.List;

/**
 * Base interface for REST endpoint handlers.
 * Implementations declare routes and produce ToXContentObject responses.
 * 
 * This interface follows OpenSearch's REST handler patterns, where each handler
 * declares the routes it serves and handles requests by returning serializable
 * response objects.
 * 
 * Requirements: 4.1, 4.2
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
     * Implementations should:
     * - Extract path parameters via ctx.pathParam()
     * - Extract query parameters via ctx.queryParam()
     * - Load required data from services
     * - Return an appropriate ToXContentObject response
     * 
     * If an error occurs, implementations should throw an appropriate exception
     * which will be mapped to an error response by the server's exception handlers.
     * 
     * @param ctx the Javalin context containing request information
     * @return a ToXContentObject that will be serialized to the response body
     * @throws Exception if an error occurs during request processing
     */
    ToXContentObject handleRequest(Context ctx) throws Exception;
}
