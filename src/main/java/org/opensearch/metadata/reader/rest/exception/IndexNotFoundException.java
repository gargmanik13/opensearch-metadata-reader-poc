/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.rest.exception;

/**
 * Exception thrown when a requested index is not found.
 * <p>
 * This exception maps to HTTP 404 status code in the REST API.
 * <p>
 * Requirements: 6.1
 */
public class IndexNotFoundException extends RuntimeException {

    private final String index;

    /**
     * Creates a new IndexNotFoundException for the specified index.
     *
     * @param index the name of the index that was not found
     */
    public IndexNotFoundException(String index) {
        super("no such index [" + index + "]");
        this.index = index;
    }

    /**
     * Creates a new IndexNotFoundException with a custom message.
     *
     * @param index   the name of the index that was not found
     * @param message additional context about why the index was not found
     */
    public IndexNotFoundException(String index, String message) {
        super("no such index [" + index + "]: " + message);
        this.index = index;
    }

    /**
     * Creates a new IndexNotFoundException with a cause.
     *
     * @param index the name of the index that was not found
     * @param cause the underlying cause of the exception
     */
    public IndexNotFoundException(String index, Throwable cause) {
        super("no such index [" + index + "]", cause);
        this.index = index;
    }

    /**
     * Returns the name of the index that was not found.
     *
     * @return the index name
     */
    public String getIndex() {
        return index;
    }
}
