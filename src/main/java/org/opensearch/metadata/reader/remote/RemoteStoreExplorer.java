/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Remote Store Explorer
 */

package org.opensearch.metadata.reader.remote;

import org.opensearch.metadata.reader.remote.manifest.ManifestDiscoveryException;
import org.opensearch.metadata.reader.source.MetadataSource;

import java.io.IOException;
import java.util.List;

/**
 * Explores the remote store to discover the latest committed manifest file.
 * <p>
 * Replicates the path construction from OpenSearch's {@code RemoteClusterStateUtils}
 * and {@code RemoteManifestManager}:
 * <pre>
 * s3://bucket/cluster-state/{base64(clusterName)}/cluster-state/{clusterUUID}/manifest/
 * </pre>
 */
public class RemoteStoreExplorer {

    /** Matches {@code RemoteClusterStateUtils.CLUSTER_STATE_PATH_TOKEN} */
    private static final String CLUSTER_STATE_PATH_TOKEN = "cluster-state/";
    private static final String MANIFEST_TOKEN = "manifest/";
    private static final String COMMITTED_MARKER = "__C__";

    /**
     * Discovers the latest committed manifest by navigating the remote store
     * using the same path structure as OpenSearch.
     */
    public String findLatestManifest(MetadataSource source, String remoteStoreUri) throws IOException {
        String base = ensureTrailingSlash(remoteStoreUri) + CLUSTER_STATE_PATH_TOKEN;

        // Step 1: List under cluster-state/ → find base64-encoded cluster name
        String clusterNamePrefix = findFirstPrefix(source, base, "cluster name");

        // Step 2: Append cluster-state/ (the constant CLUSTER_STATE_PATH_TOKEN)
        String clusterStatePath = clusterNamePrefix + CLUSTER_STATE_PATH_TOKEN;

        // Step 3: List under cluster-state/ → find cluster UUID
        String clusterUuidPrefix = findFirstPrefix(source, clusterStatePath, "cluster UUID");

        // Step 4: List manifest files, prefer committed
        String manifestDir = clusterUuidPrefix + MANIFEST_TOKEN;
        List<String> manifests = source.listObjects(manifestDir);
        if (manifests.isEmpty()) {
            throw new ManifestDiscoveryException("No manifest files found at: " + manifestDir);
        }
        return manifests.stream()
            .filter(m -> m.contains(COMMITTED_MARKER))
            .findFirst()
            .orElse(manifests.get(0));
    }

    private String findFirstPrefix(MetadataSource source, String parentUri, String label) throws IOException {
        List<String> children = source.listObjects(parentUri);
        return children.stream()
            .filter(c -> c.endsWith("/"))
            .findFirst()
            .orElseThrow(() -> new ManifestDiscoveryException(
                "No " + label + " found at: " + parentUri));
    }

    private static String ensureTrailingSlash(String uri) {
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
