/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Table Data Model
 */

package org.opensearch.metadata.reader.rest.format;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A mutable table data structure following OpenSearch's {@code org.opensearch.common.Table} pattern.
 * <p>
 * Provides a builder-style API for constructing tables with headers and rows:
 * <pre>{@code
 * Table table = new Table()
 *     .startHeaders()
 *     .addCell("index", "alias:i;desc:index name")
 *     .addCell("health", "alias:h;desc:health status")
 *     .endHeaders()
 *     .startRow()
 *     .addCell("my-index")
 *     .addCell("green")
 *     .endRow();
 * }</pre>
 * <p>
 * Cell attributes use semicolon-delimited format: {@code "alias:i;desc:index name"}
 * <p>
 * Requirements: 3.3
 */
public class Table {

    /**
     * Represents a cell in the table with a value and optional attributes.
     *
     * @param value the cell value (can be any object)
     * @param attr  the cell attributes as key-value pairs (e.g., alias, desc)
     */
    public record Cell(Object value, Map<String, String> attr) {
        /**
         * Creates a cell with a value and no attributes.
         *
         * @param value the cell value
         */
        public Cell(Object value) {
            this(value, Map.of());
        }
    }

    private final List<Cell> headers = new ArrayList<>();
    private final List<List<Cell>> rows = new ArrayList<>();
    private List<Cell> currentCells;
    private boolean inHeaders = false;

    /**
     * Starts building the header row.
     * Must be followed by {@link #addCell(Object)} or {@link #addCell(Object, String)} calls,
     * then {@link #endHeaders()}.
     *
     * @return this table for method chaining
     * @throws IllegalStateException if already in headers or row building mode
     */
    public Table startHeaders() {
        if (inHeaders) {
            throw new IllegalStateException("Already in headers mode");
        }
        if (currentCells != null) {
            throw new IllegalStateException("Cannot start headers while building a row");
        }
        inHeaders = true;
        currentCells = new ArrayList<>();
        return this;
    }

    /**
     * Ends the header row and stores the headers.
     *
     * @return this table for method chaining
     * @throws IllegalStateException if not in headers mode
     */
    public Table endHeaders() {
        if (!inHeaders) {
            throw new IllegalStateException("Not in headers mode");
        }
        headers.clear();
        headers.addAll(currentCells);
        currentCells = null;
        inHeaders = false;
        return this;
    }

    /**
     * Starts building a new data row.
     * Must be followed by {@link #addCell(Object)} calls, then {@link #endRow()}.
     *
     * @return this table for method chaining
     * @throws IllegalStateException if already building a row or in headers mode
     */
    public Table startRow() {
        if (inHeaders) {
            throw new IllegalStateException("Cannot start row while in headers mode");
        }
        if (currentCells != null) {
            throw new IllegalStateException("Already building a row");
        }
        currentCells = new ArrayList<>();
        return this;
    }

    /**
     * Ends the current data row and adds it to the table.
     *
     * @return this table for method chaining
     * @throws IllegalStateException if not building a row
     */
    public Table endRow() {
        if (currentCells == null) {
            throw new IllegalStateException("Not building a row");
        }
        if (inHeaders) {
            throw new IllegalStateException("Cannot end row while in headers mode");
        }
        rows.add(new ArrayList<>(currentCells));
        currentCells = null;
        return this;
    }

    /**
     * Adds a cell with a value and no attributes to the current row or headers.
     *
     * @param value the cell value
     * @return this table for method chaining
     * @throws IllegalStateException if not building headers or a row
     */
    public Table addCell(Object value) {
        if (currentCells == null) {
            throw new IllegalStateException("Not building headers or a row. Call startHeaders() or startRow() first.");
        }
        currentCells.add(new Cell(value, Map.of()));
        return this;
    }

    /**
     * Adds a cell with a value and attributes to the current row or headers.
     * <p>
     * Attributes use semicolon-delimited format: {@code "alias:i;desc:index name"}
     *
     * @param value      the cell value
     * @param attributes the attributes string in semicolon-delimited format
     * @return this table for method chaining
     * @throws IllegalStateException if not building headers or a row
     */
    public Table addCell(Object value, String attributes) {
        if (currentCells == null) {
            throw new IllegalStateException("Not building headers or a row. Call startHeaders() or startRow() first.");
        }
        Map<String, String> attr = parseAttributes(attributes);
        currentCells.add(new Cell(value, attr));
        return this;
    }

    /**
     * Parses a semicolon-delimited attribute string into a map.
     * <p>
     * Format: {@code "key1:value1;key2:value2"}
     * Example: {@code "alias:i;desc:index name"} → {@code {alias=i, desc=index name}}
     *
     * @param attributes the attributes string
     * @return a map of attribute key-value pairs
     */
    private Map<String, String> parseAttributes(String attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return Map.of();
        }
        
        Map<String, String> result = new LinkedHashMap<>();
        String[] pairs = attributes.split(";");
        for (String pair : pairs) {
            int colonIndex = pair.indexOf(':');
            if (colonIndex > 0) {
                String key = pair.substring(0, colonIndex).trim();
                String value = pair.substring(colonIndex + 1).trim();
                if (!key.isEmpty()) {
                    result.put(key, value);
                }
            }
        }
        return result;
    }

    /**
     * Returns the list of header cells.
     *
     * @return the headers (unmodifiable view)
     */
    public List<Cell> getHeaders() {
        return List.copyOf(headers);
    }

    /**
     * Returns the list of data rows, where each row is a list of cells.
     *
     * @return the rows (unmodifiable view)
     */
    public List<List<Cell>> getRows() {
        List<List<Cell>> result = new ArrayList<>();
        for (List<Cell> row : rows) {
            result.add(List.copyOf(row));
        }
        return List.copyOf(result);
    }

    /**
     * Returns a column-oriented view of the table data.
     * <p>
     * Maps each header's string value to the list of cells in that column.
     * The header value is converted to string using {@link Object#toString()}.
     *
     * @return a map from header name to list of cell values in that column
     */
    public Map<String, List<Cell>> getAsMap() {
        Map<String, List<Cell>> result = new LinkedHashMap<>();
        
        // Initialize columns for each header
        for (Cell header : headers) {
            String headerName = header.value() != null ? header.value().toString() : "";
            result.put(headerName, new ArrayList<>());
        }
        
        // Populate columns from rows
        for (List<Cell> row : rows) {
            for (int i = 0; i < headers.size() && i < row.size(); i++) {
                String headerName = headers.get(i).value() != null 
                    ? headers.get(i).value().toString() 
                    : "";
                result.get(headerName).add(row.get(i));
            }
        }
        
        return result;
    }

    /**
     * Returns a map from alias to header name.
     * <p>
     * Parses the "alias" attribute from each header cell and maps it to the header's value.
     * Headers without an alias attribute are not included in the map.
     *
     * @return a map from alias to header name
     */
    public Map<String, String> getAliasMap() {
        Map<String, String> result = new LinkedHashMap<>();
        
        for (Cell header : headers) {
            String alias = header.attr().get("alias");
            if (alias != null && !alias.isEmpty()) {
                String headerName = header.value() != null ? header.value().toString() : "";
                result.put(alias, headerName);
            }
        }
        
        return result;
    }
}
