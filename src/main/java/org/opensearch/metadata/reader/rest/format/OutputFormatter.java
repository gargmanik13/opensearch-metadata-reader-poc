/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Output Formatter
 */

package org.opensearch.metadata.reader.rest.format;

import org.opensearch.common.xcontent.XContentType;
import org.opensearch.core.xcontent.ToXContent;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Bridges ToXContentObject responses to wire format (JSON, YAML, or table).
 * Uses XContentBuilder for JSON/YAML serialization, with custom logic for table format.
 * <p>
 * Supported formats:
 * <ul>
 *   <li>json (default) - application/json</li>
 *   <li>yaml - application/yaml</li>
 *   <li>table - text/plain (requires Tabulatable response)</li>
 * </ul>
 * <p>
 * Requirements: 3.1, 3.2, 3.4, 3.5
 */
public class OutputFormatter {

    /**
     * Represents formatted output with body content and content type.
     *
     * @param body        the serialized response body
     * @param contentType the HTTP Content-Type header value
     */
    public record FormattedOutput(String body, String contentType) {}

    /**
     * Formats a ToXContentObject response into the requested wire format.
     *
     * @param response    the response object to serialize
     * @param formatParam the requested format (json, yaml, table), null defaults to json
     * @param pretty      whether to pretty-print the output with indentation
     * @return the formatted output with body and content type
     * @throws IOException              if serialization fails
     * @throws IllegalArgumentException if the format is not supported (results in HTTP 400)
     */
    public FormattedOutput format(ToXContentObject response, String formatParam, boolean pretty)
            throws IOException {
        return format(response, formatParam, pretty, false, null, null);
    }

    /**
     * Formats a ToXContentObject response into the requested wire format with table-specific options.
     *
     * @param response        the response object to serialize
     * @param formatParam     the requested format (json, yaml, table), null defaults to json
     * @param pretty          whether to pretty-print the output with indentation
     * @param verbose         if true and format is table, include header row (?v parameter)
     * @param selectedColumns comma-separated list of columns to display (?h parameter)
     * @param sortSpec        sort specification in format "column:asc" or "column:desc" (?s parameter)
     * @return the formatted output with body and content type
     * @throws IOException              if serialization fails
     * @throws IllegalArgumentException if the format is not supported (results in HTTP 400)
     */
    public FormattedOutput format(ToXContentObject response, String formatParam, boolean pretty,
                                   boolean verbose, String selectedColumns, String sortSpec)
            throws IOException {
        String format = formatParam != null ? formatParam.toLowerCase() : "json";
        
        return switch (format) {
            case "json" -> formatXContent(response, XContentType.JSON, pretty);
            case "yaml" -> formatXContent(response, XContentType.YAML, pretty);
            case "table" -> formatTable(response, pretty, verbose, selectedColumns, sortSpec);
            default -> throw new IllegalArgumentException(
                "Unsupported format [" + formatParam + "]. Supported: json, yaml, table");
        };
    }

    /**
     * Serializes a ToXContentObject using XContentBuilder for JSON or YAML format.
     *
     * @param obj    the object to serialize
     * @param type   the XContentType (JSON or YAML)
     * @param pretty whether to enable pretty printing
     * @return the formatted output
     * @throws IOException if serialization fails
     */
    private FormattedOutput formatXContent(ToXContentObject obj, XContentType type, boolean pretty)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XContentBuilder builder = new XContentBuilder(type.xContent(), out)) {
            if (pretty) {
                builder.prettyPrint();
            }
            obj.toXContent(builder, ToXContent.EMPTY_PARAMS);
        }
        return new FormattedOutput(out.toString(), type.mediaTypeWithoutParameters());
    }

    /**
     * Formats a response as a plain-text table.
     * If the response implements Tabulatable, it will be rendered as a table.
     * Otherwise, falls back to JSON format.
     *
     * @param obj             the object to format
     * @param pretty          whether to enable pretty printing (used for JSON fallback)
     * @param verbose         if true, include header row in output
     * @param selectedColumns comma-separated list of columns to display
     * @param sortSpec        sort specification in format "column:asc" or "column:desc"
     * @return the formatted output
     * @throws IOException if serialization fails
     */
    private FormattedOutput formatTable(ToXContentObject obj, boolean pretty,
                                         boolean verbose, String selectedColumns, String sortSpec) 
            throws IOException {
        if (obj instanceof Tabulatable tab) {
            Table table = tab.toTable();
            String rendered = new TableRenderer().render(table, verbose, selectedColumns, sortSpec);
            return new FormattedOutput(rendered, "text/plain");
        }
        
        // Fallback to JSON for non-Tabulatable responses
        return formatXContent(obj, XContentType.JSON, pretty);
    }
}
