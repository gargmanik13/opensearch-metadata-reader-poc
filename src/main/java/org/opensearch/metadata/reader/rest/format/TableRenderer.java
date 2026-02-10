/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Table Renderer
 */

package org.opensearch.metadata.reader.rest.format;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Renders {@link Table} objects as aligned plain-text output, following OpenSearch's
 * {@code RestTable} patterns.
 * <p>
 * Supports the following query parameters:
 * <ul>
 *   <li>{@code ?v} - Include header row in output (verbose mode)</li>
 *   <li>{@code ?h=col1,col2} - Select specific columns (supports alias resolution)</li>
 *   <li>{@code ?s=col:asc} or {@code ?s=col:desc} - Sort rows by column</li>
 * </ul>
 * <p>
 * Example output with {@code ?v}:
 * <pre>
 * index     health status
 * my-index  green  open
 * test-idx  yellow open
 * </pre>
 * <p>
 * Requirements: 3.3
 *
 * @see Table
 * @see Tabulatable
 */
public class TableRenderer {

    /**
     * Renders a table as aligned plain-text.
     *
     * @param table           the table to render
     * @param verbose         if true, include the header row in output
     * @param selectedColumns comma-separated list of columns to display (supports aliases),
     *                        null or empty means all columns
     * @param sortSpec        sort specification in format "column:asc" or "column:desc",
     *                        null means no sorting
     * @return the rendered table as a string
     */
    public String render(Table table, boolean verbose, String selectedColumns, String sortSpec) {
        if (table == null) {
            return "";
        }

        List<Table.Cell> headers = table.getHeaders();
        List<List<Table.Cell>> rows = table.getRows();

        if (headers.isEmpty()) {
            return "";
        }

        // 1. Build display headers - resolve ?h, expand aliases
        List<Integer> displayColumnIndices = buildDisplayColumnIndices(headers, selectedColumns, table.getAliasMap());

        // 2. Get row order - resolve ?s, sort with comparator
        List<Integer> rowOrder = getRowOrder(rows, headers, sortSpec, table.getAliasMap());

        // 3. Build widths - calculate max width per column
        int[] widths = buildWidths(headers, rows, displayColumnIndices);

        // 4. Render output
        StringBuilder sb = new StringBuilder();

        // Render header row if verbose
        if (verbose) {
            sb.append(renderRow(headers, displayColumnIndices, widths, true));
            sb.append("\n");
        }

        // 5. Render data rows with padding
        for (int rowIndex : rowOrder) {
            List<Table.Cell> row = rows.get(rowIndex);
            sb.append(renderRow(row, displayColumnIndices, widths, false));
            sb.append("\n");
        }

        // Remove trailing newline if present
        if (!sb.isEmpty() && sb.charAt(sb.length() - 1) == '\n') {
            sb.setLength(sb.length() - 1);
        }

        return sb.toString();
    }

    /**
     * Builds the list of column indices to display based on the selected columns parameter.
     * Supports both full column names and aliases.
     *
     * @param headers         the table headers
     * @param selectedColumns comma-separated list of columns to display
     * @param aliasMap        map from alias to header name
     * @return list of column indices to display
     */
    private List<Integer> buildDisplayColumnIndices(List<Table.Cell> headers, String selectedColumns,
                                                     Map<String, String> aliasMap) {
        if (selectedColumns == null || selectedColumns.trim().isEmpty()) {
            // Return all columns
            List<Integer> indices = new ArrayList<>();
            for (int i = 0; i < headers.size(); i++) {
                indices.add(i);
            }
            return indices;
        }

        // Build reverse alias map (header name -> alias) and header name -> index map
        Map<String, Integer> headerNameToIndex = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String headerName = cellToString(headers.get(i));
            headerNameToIndex.put(headerName.toLowerCase(), i);
        }

        // Also map aliases to indices
        Map<String, Integer> aliasToIndex = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : aliasMap.entrySet()) {
            String alias = entry.getKey().toLowerCase();
            String headerName = entry.getValue().toLowerCase();
            Integer index = headerNameToIndex.get(headerName);
            if (index != null) {
                aliasToIndex.put(alias, index);
            }
        }

        // Parse selected columns and resolve to indices
        List<Integer> indices = new ArrayList<>();
        String[] columns = selectedColumns.split(",");
        for (String col : columns) {
            String trimmed = col.trim().toLowerCase();
            if (trimmed.isEmpty()) {
                continue;
            }

            // Try to find by header name first
            Integer index = headerNameToIndex.get(trimmed);
            if (index == null) {
                // Try to find by alias
                index = aliasToIndex.get(trimmed);
            }

            if (index != null && !indices.contains(index)) {
                indices.add(index);
            }
        }

        return indices;
    }

    /**
     * Determines the order of rows based on the sort specification.
     *
     * @param rows     the table rows
     * @param headers  the table headers
     * @param sortSpec sort specification in format "column:asc" or "column:desc"
     * @param aliasMap map from alias to header name
     * @return list of row indices in sorted order
     */
    private List<Integer> getRowOrder(List<List<Table.Cell>> rows, List<Table.Cell> headers,
                                       String sortSpec, Map<String, String> aliasMap) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            order.add(i);
        }

        if (sortSpec == null || sortSpec.trim().isEmpty()) {
            return order;
        }

        // Parse sort spec: "column:asc" or "column:desc"
        String[] parts = sortSpec.split(":");
        String sortColumn = parts[0].trim().toLowerCase();
        boolean ascending = parts.length < 2 || !"desc".equalsIgnoreCase(parts[1].trim());

        // Find the column index to sort by
        int sortColumnIndex = findColumnIndex(headers, sortColumn, aliasMap);
        if (sortColumnIndex < 0) {
            // Column not found, return original order
            return order;
        }

        // Sort the row indices
        final int finalSortColumnIndex = sortColumnIndex;
        order.sort((i1, i2) -> {
            List<Table.Cell> row1 = rows.get(i1);
            List<Table.Cell> row2 = rows.get(i2);

            String val1 = finalSortColumnIndex < row1.size() ? cellToString(row1.get(finalSortColumnIndex)) : "";
            String val2 = finalSortColumnIndex < row2.size() ? cellToString(row2.get(finalSortColumnIndex)) : "";

            // Try numeric comparison first
            int cmp = compareValues(val1, val2);
            return ascending ? cmp : -cmp;
        });

        return order;
    }

    /**
     * Finds the column index for a given column name or alias.
     *
     * @param headers    the table headers
     * @param columnName the column name or alias to find
     * @param aliasMap   map from alias to header name
     * @return the column index, or -1 if not found
     */
    private int findColumnIndex(List<Table.Cell> headers, String columnName, Map<String, String> aliasMap) {
        // Try to find by header name first
        for (int i = 0; i < headers.size(); i++) {
            String headerName = cellToString(headers.get(i)).toLowerCase();
            if (headerName.equals(columnName)) {
                return i;
            }
        }

        // Try to find by alias
        String resolvedName = aliasMap.get(columnName);
        if (resolvedName != null) {
            for (int i = 0; i < headers.size(); i++) {
                String headerName = cellToString(headers.get(i)).toLowerCase();
                if (headerName.equals(resolvedName.toLowerCase())) {
                    return i;
                }
            }
        }

        return -1;
    }

    /**
     * Compares two string values, attempting numeric comparison first.
     *
     * @param val1 first value
     * @param val2 second value
     * @return comparison result
     */
    private int compareValues(String val1, String val2) {
        // Try numeric comparison
        try {
            double d1 = Double.parseDouble(val1);
            double d2 = Double.parseDouble(val2);
            return Double.compare(d1, d2);
        } catch (NumberFormatException e) {
            // Fall back to string comparison
            return val1.compareToIgnoreCase(val2);
        }
    }

    /**
     * Calculates the maximum width for each displayed column.
     *
     * @param headers              the table headers
     * @param rows                 the table rows
     * @param displayColumnIndices the indices of columns to display
     * @return array of column widths
     */
    private int[] buildWidths(List<Table.Cell> headers, List<List<Table.Cell>> rows,
                               List<Integer> displayColumnIndices) {
        int[] widths = new int[displayColumnIndices.size()];

        // Consider header widths
        for (int i = 0; i < displayColumnIndices.size(); i++) {
            int colIndex = displayColumnIndices.get(i);
            if (colIndex < headers.size()) {
                widths[i] = cellToString(headers.get(colIndex)).length();
            }
        }

        // Consider row widths
        for (List<Table.Cell> row : rows) {
            for (int i = 0; i < displayColumnIndices.size(); i++) {
                int colIndex = displayColumnIndices.get(i);
                if (colIndex < row.size()) {
                    int cellWidth = cellToString(row.get(colIndex)).length();
                    widths[i] = Math.max(widths[i], cellWidth);
                }
            }
        }

        return widths;
    }

    /**
     * Renders a single row with proper padding.
     *
     * @param cells                the cells in the row
     * @param displayColumnIndices the indices of columns to display
     * @param widths               the column widths for padding
     * @param isHeader             whether this is the header row
     * @return the rendered row as a string
     */
    private String renderRow(List<Table.Cell> cells, List<Integer> displayColumnIndices,
                              int[] widths, boolean isHeader) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < displayColumnIndices.size(); i++) {
            int colIndex = displayColumnIndices.get(i);
            String value = colIndex < cells.size() ? cellToString(cells.get(colIndex)) : "";

            // Left-align and pad to column width
            sb.append(padRight(value, widths[i]));

            // Add space between columns (except after last column)
            if (i < displayColumnIndices.size() - 1) {
                sb.append(" ");
            }
        }

        return sb.toString();
    }

    /**
     * Converts a cell value to its string representation.
     *
     * @param cell the cell to convert
     * @return the string representation of the cell value
     */
    private String cellToString(Table.Cell cell) {
        if (cell == null || cell.value() == null) {
            return "";
        }
        return cell.value().toString();
    }

    /**
     * Pads a string to the right with spaces to reach the specified width.
     *
     * @param value the string to pad
     * @param width the target width
     * @return the padded string
     */
    private String padRight(String value, int width) {
        if (value.length() >= width) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value);
        while (sb.length() < width) {
            sb.append(' ');
        }
        return sb.toString();
    }
}
