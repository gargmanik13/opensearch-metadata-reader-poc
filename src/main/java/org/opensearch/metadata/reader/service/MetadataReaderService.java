/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.service;

import org.opensearch.core.compress.Compressor;
import org.opensearch.metadata.reader.compress.SimpleDeflateCompressor;
import org.opensearch.metadata.reader.source.MetadataSource;
import org.opensearch.metadata.reader.source.S3MetadataSource;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.remote.RemoteIndexMetadataModel;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * Service for reading index metadata from various remote storage sources.
 * <p>
 * Uses {@link RemoteIndexMetadataModel} from libs/metadata to deserialize
 * the metadata. Automatically handles compression detection using SimpleDeflateCompressor.
 * <p>
 * Storage backend resolution follows a pattern inspired by OpenSearch's
 * {@code RepositoriesService} / {@code RepositoryPlugin} architecture:
 * a registry of source factories is consulted to find the appropriate backend
 * for a given URI scheme. New backends are added by implementing {@link MetadataSource}
 * and registering a factory entry in {@link #SOURCE_FACTORIES}.
 */
public class MetadataReaderService {

    /**
     * Registry of metadata source factories.
     * <p>
     * Each entry maps a URI scheme check to a constructor that creates a fully-configured source.
     * To add a new remote storage backend:
     * <ol>
     *   <li>Implement {@link MetadataSource} for the new backend (e.g., {@code GcsMetadataSource})</li>
     *   <li>Add a {@link SourceFactory} entry to this list with a scheme check and constructor</li>
     * </ol>
     */
    private static final List<SourceFactory> SOURCE_FACTORIES = List.of(
        // S3: handles s3:// URIs
        new SourceFactory(
            path -> path != null && path.toLowerCase().startsWith("s3://"),
            S3MetadataSource::new
        )

        // Future backends:
        // new SourceFactory(path -> path != null && path.toLowerCase().startsWith("gs://"), GcsMetadataSource::new),
        // new SourceFactory(path -> path != null && path.toLowerCase().startsWith("az://"), AzureBlobMetadataSource::new),
    );

    private final RemoteIndexMetadataModel reader;

    /**
     * Creates a MetadataReaderService with default compression support.
     */
    public MetadataReaderService() {
        this.reader = new RemoteIndexMetadataModel(new SimpleDeflateCompressor());
    }

    /**
     * Creates a MetadataReaderService with a custom compressor.
     *
     * @param compressor the compressor to use, or null for no compression support
     */
    public MetadataReaderService(Compressor compressor) {
        this.reader = new RemoteIndexMetadataModel(compressor);
    }

    /**
     * Reads index metadata from the specified source and path.
     *
     * @param source the metadata source
     * @param path   the path to the metadata
     * @return the deserialized IndexMetadataModel
     * @throws MetadataReaderException if reading or parsing fails
     */
    public IndexMetadataModel readMetadata(MetadataSource source, String path) {
        try (InputStream inputStream = source.readMetadata(path)) {
            return reader.deserialize(inputStream);
        } catch (IOException e) {
            throw new MetadataReaderException("Failed to read metadata from: " + path, e);
        }
    }

    /**
     * Creates an appropriate MetadataSource for the given remote path.
     * <p>
     * Iterates through the registered {@link #SOURCE_FACTORIES} and uses each factory's
     * scheme predicate to find a matching backend. This is similar
     * to how OpenSearch's {@code RepositoriesService} resolves repository types from a
     * type-string registry.
     *
     * @param remoteStore the remote store URI (e.g., {@code s3://my-bucket})
     * @param region      cloud provider region (optional, can be null)
     * @param endpoint    custom endpoint URL (optional, can be null)
     * @return the appropriate MetadataSource for the URI scheme
     * @throws IllegalArgumentException if the URI is null/empty or no registered source can handle it
     */
    public static MetadataSource createSource(String remoteStore, String region, String endpoint) {
        if (remoteStore == null || remoteStore.isBlank()) {
            throw new IllegalArgumentException("Remote store URI must not be null or empty");
        }

        for (SourceFactory factory : SOURCE_FACTORIES) {
            if (factory.canHandle().test(remoteStore)) {
                return factory.constructor().apply(region, endpoint);
            }
        }

        throw new IllegalArgumentException(
            "Unsupported remote store scheme: " + remoteStore + ". Supported schemes: s3://"
        );
    }

    /**
     * Associates a URI scheme predicate with a constructor that creates a fully-configured source.
     *
     * @param canHandle   predicate that checks if a path's URI scheme matches this backend
     * @param constructor factory that creates a configured source given (region, endpoint)
     */
    private record SourceFactory(Predicate<String> canHandle, BiFunction<String, String, MetadataSource> constructor) {}
}
