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

/**
 * Interface for reading metadata from remote storage backends.
 * <p>
 * Implementations provide access to specific storage systems (e.g., S3, Azure Blob, GCS).
 * This follows a pattern similar to OpenSearch's {@code RepositoryPlugin} / {@code BlobStore}
 * architecture, where each storage backend is a self-contained implementation that declares
 * which URI schemes it supports via {@link #canHandle(String)}.
 * <p>
 * To add a new remote storage backend:
 * <ol>
 *   <li>Implement this interface for the new backend</li>
 *   <li>Register it in {@link org.opensearch.metadata.reader.service.MetadataReaderService#createSource(String, String, String)}</li>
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
     * Checks if this source can handle the given path based on its URI scheme.
     * <p>
     * Used by {@link org.opensearch.metadata.reader.service.MetadataReaderService#createSource(String, String, String)} to select
     * the appropriate source implementation for a given path. Each implementation should
     * check the URI scheme prefix (e.g., {@code s3://}, {@code gs://}, {@code az://}).
     *
     * @param path the path to check
     * @return true if this source can handle the path
     */
    boolean canHandle(String path);
}
