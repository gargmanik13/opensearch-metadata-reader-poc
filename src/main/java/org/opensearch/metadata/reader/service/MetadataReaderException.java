/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.service;

/**
 * Exception thrown when metadata reading fails.
 */
public class MetadataReaderException extends RuntimeException {

    public MetadataReaderException(String message) {
        super(message);
    }

    public MetadataReaderException(String message, Throwable cause) {
        super(message, cause);
    }
}
