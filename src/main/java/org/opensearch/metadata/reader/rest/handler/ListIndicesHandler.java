/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - List Indices Handler
 */

package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.metadata.reader.remote.manifest.ManifestDiscoveryService;
import org.opensearch.metadata.reader.remote.manifest.ManifestIndices;
import org.opensearch.metadata.reader.service.MetadataReaderService;
import org.opensearch.metadata.reader.source.MetadataSource;
import org.opensearch.metadata.reader.rest.response.ListIndicesResponse;

import java.util.List;

/**
 * REST handler for listing indices from the cluster metadata manifest.
 * <p>
 * Route: GET /_cat/indices
 */
public class ListIndicesHandler implements RestHandler {

    private final ManifestDiscoveryService discoveryService;
    private final String defaultRemoteStore;
    private final String defaultRegion;

    public ListIndicesHandler(ManifestDiscoveryService discoveryService, String defaultRemoteStore, String defaultRegion) {
        this.discoveryService = discoveryService;
        this.defaultRemoteStore = defaultRemoteStore;
        this.defaultRegion = defaultRegion;
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route("GET", "/_cat/indices"));
    }

    @Override
    public ToXContentObject handleRequest(Context ctx) throws Exception {
        String remoteStore = resolveParam(ctx, "remote_store", defaultRemoteStore);
        String region = resolveParam(ctx, "region", defaultRegion);

        if (remoteStore == null || remoteStore.isBlank()) {
            throw new IllegalArgumentException("Missing required parameter: remote_store");
        }

        try (MetadataSource source = MetadataReaderService.createSource(remoteStore, region, null)) {
            ManifestIndices manifest = discoveryService.discoverIndices(source, remoteStore);
            return new ListIndicesResponse(manifest);
        }
    }
}
