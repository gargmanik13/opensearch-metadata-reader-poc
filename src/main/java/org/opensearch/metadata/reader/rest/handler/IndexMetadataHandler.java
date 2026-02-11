/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Index Metadata Handler
 */

package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.reader.remote.manifest.ManifestDiscoveryService;
import org.opensearch.metadata.reader.remote.manifest.ManifestIndices;
import org.opensearch.metadata.reader.rest.exception.IndexNotFoundException;
import org.opensearch.metadata.reader.service.MetadataReaderService;
import org.opensearch.metadata.reader.source.MetadataSource;
import org.opensearch.metadata.reader.rest.response.GetIndexMetadataResponse;
import org.opensearch.metadata.reader.rest.response.IndexAliasesResponse;
import org.opensearch.metadata.reader.rest.response.IndexMappingsResponse;
import org.opensearch.metadata.reader.rest.response.IndexSettingsResponse;

import java.util.List;

/**
 * REST handler for index metadata endpoints using manifest-based discovery.
 * <p>
 * Routes:
 * <ul>
 *   <li>GET /{index} - Full index metadata</li>
 *   <li>GET /{index}/_aliases - Aliases only</li>
 *   <li>GET /{index}/_mappings - Mappings only</li>
 *   <li>GET /{index}/_settings - Settings only</li>
 * </ul>
 */
public class IndexMetadataHandler implements RestHandler {

    private final MetadataReaderService service;
    private final ManifestDiscoveryService discoveryService;
    private final String defaultRemoteStore;
    private final String defaultRegion;

    public IndexMetadataHandler(MetadataReaderService service, ManifestDiscoveryService discoveryService,
                                String defaultRemoteStore, String defaultRegion) {
        this.service = service;
        this.discoveryService = discoveryService;
        this.defaultRemoteStore = defaultRemoteStore;
        this.defaultRegion = defaultRegion;
    }

    @Override
    public List<Route> routes() {
        return List.of(
            new Route("GET", "/{index}"),
            new Route("GET", "/{index}/_aliases"),
            new Route("GET", "/{index}/_mappings"),
            new Route("GET", "/{index}/_settings")
        );
    }

    @Override
    public ToXContentObject handleRequest(Context ctx) throws Exception {
        String indexName = ctx.pathParam("index");
        String remoteStore = resolveParam(ctx, "remote_store", defaultRemoteStore);
        String region = resolveParam(ctx, "region", defaultRegion);

        if (remoteStore == null || remoteStore.isBlank()) {
            throw new IllegalArgumentException("Missing required parameter: remote_store");
        }

        IndexMetadataModel metadata;
        try (MetadataSource source = MetadataReaderService.createSource(remoteStore, region, null)) {
            // Discover manifest and resolve index path
            ManifestIndices manifest = discoveryService.discoverIndices(source, remoteStore);
            ManifestIndices.IndexEntry entry;
            try {
                entry = manifest.findByName(indexName);
            } catch (IllegalArgumentException e) {
                throw new IndexNotFoundException(indexName);
            }

            // Fetch index metadata using the uploaded filename from the manifest
            metadata = service.readMetadata(source, entry.uploadedFilename());
        }

        String matchedPath = ctx.matchedPath();
        if (matchedPath.endsWith("/_aliases")) {
            return new IndexAliasesResponse(metadata);
        } else if (matchedPath.endsWith("/_mappings")) {
            return new IndexMappingsResponse(metadata);
        } else if (matchedPath.endsWith("/_settings")) {
            return new IndexSettingsResponse(metadata);
        } else {
            return new GetIndexMetadataResponse(metadata);
        }
    }
}
