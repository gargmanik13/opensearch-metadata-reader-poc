/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Manifest Discovery Exception
 */

package org.opensearch.metadata.reader.remote.manifest;

/**
 * Exception thrown when manifest discovery fails.
 */
public class ManifestDiscoveryException extends RuntimeException {

    public ManifestDiscoveryException(String message) {
        super(message);
    }

    public ManifestDiscoveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
