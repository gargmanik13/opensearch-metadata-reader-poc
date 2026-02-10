/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Tabulatable Interface
 */

package org.opensearch.metadata.reader.rest.format;

/**
 * Interface for response objects that can be rendered as plain-text tables.
 * <p>
 * Response objects implementing this interface can be formatted using the
 * {@code ?format=table} query parameter, producing aligned columnar output
 * similar to OpenSearch's {@code _cat} APIs.
 * <p>
 * Example implementation:
 * <pre>{@code
 * public class IndexListResponse implements ToXContentObject, Tabulatable {
 *     @Override
 *     public Table toTable() {
 *         return new Table()
 *             .startHeaders()
 *             .addCell("index", "alias:i;desc:index name")
 *             .addCell("health", "alias:h;desc:health status")
 *             .endHeaders()
 *             .startRow()
 *             .addCell("my-index")
 *             .addCell("green")
 *             .endRow();
 *     }
 * }
 * }</pre>
 * <p>
 * Requirements: 3.3
 *
 * @see Table
 * @see TableRenderer
 */
public interface Tabulatable {

    /**
     * Converts this response object to a Table representation.
     * <p>
     * The returned Table should include:
     * <ul>
     *   <li>Headers with appropriate aliases and descriptions</li>
     *   <li>Data rows with values corresponding to each header column</li>
     * </ul>
     *
     * @return a Table instance representing this response's data
     */
    Table toTable();
}
