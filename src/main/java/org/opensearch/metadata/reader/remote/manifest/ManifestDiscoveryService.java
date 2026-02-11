/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Manifest Discovery Service
 */

package org.opensearch.metadata.reader.remote.manifest;

import org.opensearch.core.common.bytes.BytesArray;
import org.opensearch.core.compress.Compressor;
import org.opensearch.core.common.bytes.BytesReference;
import org.opensearch.metadata.reader.remote.RemoteStoreExplorer;
import org.opensearch.metadata.reader.source.MetadataSource;
import org.opensearch.metadata.remote.ChecksumValidator;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Orchestrates manifest-based index discovery.
 * Uses {@link RemoteStoreExplorer} to find the manifest path, then downloads
 * and deserializes it using {@link ChecksumValidator} from the opensearch-metadata library.
 */
public class ManifestDiscoveryService {

    private static final String MANIFEST_CODEC = "cluster-metadata-manifest";
    private static final int MIN_CODEC_VERSION = 0;
    private static final int MAX_CODEC_VERSION = 4;

    private final RemoteStoreExplorer explorer;
    private final ChecksumValidator checksumValidator;
    private final Compressor compressor;

    public ManifestDiscoveryService(Compressor compressor) {
        this.explorer = new RemoteStoreExplorer();
        this.checksumValidator = new ChecksumValidator();
        this.compressor = compressor;
    }

    /**
     * Discovers all indices from the latest committed manifest in the remote store.
     *
     * @param source         the metadata source for S3 operations
     * @param remoteStoreUri the remote store URI (e.g., s3://my-bucket)
     * @return parsed manifest indices with fully-resolved S3 URIs
     * @throws IOException if S3 operations fail
     * @throws ManifestDiscoveryException if the manifest path cannot be resolved
     */
    public ManifestIndices discoverIndices(MetadataSource source, String remoteStoreUri) throws IOException {
        // 1. Navigate remote store path to find the latest committed manifest
        String manifestPath = explorer.findLatestManifest(source, remoteStoreUri);

        // 2. Download manifest bytes
        byte[] rawBytes;
        try (InputStream is = source.readMetadata(manifestPath)) {
            rawBytes = is.readAllBytes();
        }

        // 3. Validate checksum and extract content
        byte[] content = checksumValidator.validateAndExtract(rawBytes, MANIFEST_CODEC, MIN_CODEC_VERSION, MAX_CODEC_VERSION);

        // 4. Decompress if needed
        if (compressor != null && compressor.isCompressed(new BytesArray(content))) {
            BytesReference uncompressed = compressor.uncompress(new BytesArray(content));
            content = BytesReference.toBytes(uncompressed);
        }

        // 5. Parse SMILE XContent → ManifestIndices
        ManifestIndices raw = ManifestIndices.fromXContent(content);

        // 6. Resolve uploadedFilename to full S3 URIs
        // The manifest stores full S3 keys from the bucket root (including hash prefix),
        // e.g., "*j10100101111011/cluster-state/.../index/.../metadata__..."
        // We just need to prepend the bucket URI to make them full S3 URIs.
        String bucketUri = remoteStoreUri.endsWith("/") ? remoteStoreUri : remoteStoreUri + "/";
        List<ManifestIndices.IndexEntry> resolved = raw.indices().stream()
            .map(e -> new ManifestIndices.IndexEntry(e.indexName(), e.indexUUID(), bucketUri + e.uploadedFilename()))
            .toList();
        return new ManifestIndices(resolved);
    }
}
