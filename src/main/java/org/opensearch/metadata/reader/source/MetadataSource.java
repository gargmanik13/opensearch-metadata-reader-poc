/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.source;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Interface for reading metadata from remote storage backends.
 * <p>
 * Implementations provide access to specific storage systems (e.g., S3, Azure Blob, GCS).
 * This follows a pattern similar to OpenSearch's {@code RepositoryPlugin} / {@code BlobStore}
 * architecture, where each storage backend is a self-contained implementation.
 * <p>
 * To add a new remote storage backend:
 * <ol>
 *   <li>Implement this interface for the new backend</li>
 *   <li>Register a {@code SourceFactory} entry in
 *       {@link org.opensearch.metadata.reader.service.MetadataReaderService} with a URI scheme
 *       predicate and constructor</li>
 * </ol>
 *
 * @see S3MetadataSource
 */
public interface MetadataSource extends Closeable {

    /**
     * Reads metadata from the specified path.
     *
     * @param path the path to the metadata (e.g., S3 URI)
     * @return an InputStream containing the raw metadata bytes
     * @throws IOException if reading fails
     */
    InputStream readMetadata(String path) throws IOException;

    /**
     * Lists object keys under the specified prefix.
     * Used for manifest discovery to explore remote store structure.
     *
     * @param prefix the prefix to list under (e.g., S3 key prefix)
     * @return list of object keys matching the prefix
     * @throws IOException if listing fails
     */
    List<String> listObjects(String prefix) throws IOException;
}
