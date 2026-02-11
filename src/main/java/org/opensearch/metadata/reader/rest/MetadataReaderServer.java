/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.rest;

import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.metadata.reader.remote.manifest.ManifestDiscoveryException;
import org.opensearch.metadata.reader.service.MetadataReaderException;
import org.opensearch.metadata.reader.rest.exception.IndexNotFoundException;
import org.opensearch.metadata.reader.rest.format.OutputFormatter;
import org.opensearch.metadata.reader.rest.handler.RestHandler;
import org.opensearch.metadata.reader.rest.response.ErrorResponse;

import java.io.IOException;
import java.util.List;

/**
 * REST API server for reading index metadata.
 * <p>
 * A thin wrapper around Javalin that registers {@link RestHandler} instances as routes
 * and configures centralized exception handlers. Response serialization is delegated
 * to {@link OutputFormatter} which supports JSON, YAML, and table formats.
 * <p>
 * Query parameters handled centrally:
 * <ul>
 *   <li>{@code format} - Output format: json (default), yaml, table</li>
 *   <li>{@code pretty} - Enable pretty-printed output</li>
 *   <li>{@code v} - Include headers in table output</li>
 *   <li>{@code h} - Select specific columns for table output</li>
 *   <li>{@code s} - Sort specification for table output</li>
 * </ul>
 */
public class MetadataReaderServer {

    private final int port;
    private final List<RestHandler> handlers;
    private final OutputFormatter formatter;
    private Javalin app;

    /**
     * Creates a new MetadataReaderServer with the specified handlers and formatter.
     *
     * @param port      the port to listen on
     * @param handlers  the list of REST handlers to register
     * @param formatter the output formatter for response serialization
     */
    public MetadataReaderServer(int port, List<RestHandler> handlers, OutputFormatter formatter) {
        this.port = port;
        this.handlers = handlers;
        this.formatter = formatter;
    }

    /**
     * Starts the server and registers all handler routes.
     */
    public void start() {
        app = Javalin.create(config -> {
            config.showJavalinBanner = false;
        });

        // Register all handler routes
        for (RestHandler handler : handlers) {
            for (RestHandler.Route route : handler.routes()) {
                registerRoute(handler, route);
            }
        }

        // Centralized exception handlers
        configureExceptionHandlers();

        app.start(port);
    }

    /**
     * Registers a single route for a handler.
     *
     * @param handler the handler to invoke for this route
     * @param route   the route definition
     */
    private void registerRoute(RestHandler handler, RestHandler.Route route) {
        switch (route.method().toUpperCase()) {
            case "GET" -> app.get(route.path(), ctx -> handleRequest(handler, ctx));
            case "POST" -> app.post(route.path(), ctx -> handleRequest(handler, ctx));
            case "PUT" -> app.put(route.path(), ctx -> handleRequest(handler, ctx));
            case "DELETE" -> app.delete(route.path(), ctx -> handleRequest(handler, ctx));
            default -> throw new IllegalArgumentException("Unsupported HTTP method: " + route.method());
        }
    }

    /**
     * Handles a request by invoking the handler and formatting the response.
     *
     * @param handler the handler to invoke
     * @param ctx     the Javalin context
     * @throws Exception if request handling fails
     */
    private void handleRequest(RestHandler handler, Context ctx) throws Exception {
        ToXContentObject response = handler.handleRequest(ctx);
        writeResponse(ctx, response);
    }

    /**
     * Writes a successful response using the OutputFormatter.
     * Extracts format/pretty/v/h/s query parameters and delegates to the formatter.
     *
     * @param ctx      the Javalin context
     * @param response the response object to serialize
     */
    private void writeResponse(Context ctx, ToXContentObject response) {
        String format = ctx.queryParam("format");
        boolean pretty = ctx.queryParam("pretty") != null;
        boolean verbose = ctx.queryParam("v") != null;
        String selectedColumns = ctx.queryParam("h");
        String sortSpec = ctx.queryParam("s");

        try {
            OutputFormatter.FormattedOutput output = formatter.format(
                response, format, pretty, verbose, selectedColumns, sortSpec);
            ctx.contentType(output.contentType());
            ctx.result(output.body());
        } catch (IOException e) {
            writeError(ctx, 500, "serialization_error", "Failed to serialize response: " + e.getMessage());
        }
    }

    /**
     * Configures centralized exception handlers for mapping exceptions to error responses.
     * <p>
     * Exception mapping:
     * <ul>
     *   <li>{@link IndexNotFoundException} → 404 Not Found</li>
     *   <li>{@link IllegalArgumentException} → 400 Bad Request</li>
     *   <li>{@link MetadataReaderException} → 500 Internal Server Error</li>
     *   <li>{@link IOException} (e.g., S3 unreachable) → 503 Service Unavailable</li>
     *   <li>All other exceptions → 500 Internal Server Error</li>
     * </ul>
     * <p>
     * Unrecognized endpoints return 400 Bad Request (not 404) to match OpenSearch behavior.
     */
    private void configureExceptionHandlers() {
        // IndexNotFoundException -> 404 Not Found
        app.exception(IndexNotFoundException.class, (e, ctx) -> {
            writeError(ctx, 404, "index_not_found_exception", e.getMessage());
        });

        // IllegalArgumentException -> 400 Bad Request
        app.exception(IllegalArgumentException.class, (e, ctx) -> {
            writeError(ctx, 400, "invalid_argument_exception", e.getMessage());
        });

        // MetadataReaderException -> 500 Internal Server Error
        app.exception(MetadataReaderException.class, (e, ctx) -> {
            writeError(ctx, 500, "metadata_parse_exception", e.getMessage());
        });

        // ManifestDiscoveryException -> 400 Bad Request (discovery failures)
        app.exception(ManifestDiscoveryException.class, (e, ctx) -> {
            writeError(ctx, 400, "manifest_discovery_exception", e.getMessage());
        });

        // IOException (e.g., S3 unreachable) -> 503 Service Unavailable
        app.exception(IOException.class, (e, ctx) -> {
            writeError(ctx, 503, "source_unavailable_exception", e.getMessage());
        });

        // Catch-all for unexpected exceptions -> 500 Internal Server Error
        app.exception(Exception.class, (e, ctx) -> {
            writeError(ctx, 500, "internal_server_error", e.getMessage());
        });

        // Handle unrecognized endpoints with 400 Bad Request
        // Javalin throws NotFoundResponse for unmatched routes
        app.exception(NotFoundResponse.class, (e, ctx) -> {
            String path = ctx.path();
            writeError(ctx, 400, "invalid_argument_exception", 
                "Unrecognized endpoint: " + path + ". Check the API documentation for valid endpoints.");
        });
    }

    /**
     * Writes an error response using the OutputFormatter.
     * Respects the requested output format (JSON, YAML, table).
     *
     * @param ctx    the Javalin context
     * @param status the HTTP status code
     * @param type   the error type identifier
     * @param reason the error reason/message
     */
    private void writeError(Context ctx, int status, String type, String reason) {
        String format = ctx.queryParam("format");
        boolean pretty = ctx.queryParam("pretty") != null;
        ErrorResponse error = new ErrorResponse(status, type, reason);
        
        try {
            OutputFormatter.FormattedOutput output = formatter.format(error, format, pretty);
            ctx.status(status);
            ctx.contentType(output.contentType());
            ctx.result(output.body());
        } catch (Exception ex) {
            // Fallback to plain JSON if formatting fails
            ctx.status(500);
            ctx.contentType("application/json");
            ctx.result("{\"error\":{\"type\":\"internal_server_error\",\"reason\":\"" + 
                escapeJson(ex.getMessage()) + "\"},\"status\":500}");
        }
    }

    /**
     * Escapes special characters in a string for JSON output.
     *
     * @param str the string to escape
     * @return the escaped string
     */
    private String escapeJson(String str) {
        if (str == null) return "null";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }

    /**
     * Stops the server.
     */
    public void stop() {
        if (app != null) {
            app.stop();
        }
    }

    /**
     * Returns the port the server is listening on.
     * If the server was started with port 0, this returns the actual assigned port.
     *
     * @return the server port
     */
    public int port() {
        return app != null ? app.port() : port;
    }
}
