/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Index Metadata Handler
 */

package org.opensearch.metadata.reader.rest.handler;

import io.javalin.http.Context;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.reader.service.MetadataReaderService;
import org.opensearch.metadata.reader.source.MetadataSource;
import org.opensearch.metadata.reader.rest.response.GetIndexMetadataResponse;
import org.opensearch.metadata.reader.rest.response.IndexAliasesResponse;
import org.opensearch.metadata.reader.rest.response.IndexMappingsResponse;
import org.opensearch.metadata.reader.rest.response.IndexSettingsResponse;

import java.util.List;

/**
 * REST handler for index metadata endpoints.
 * Uses Javalin's Context directly — no custom request wrapper needed.
 * <p>
 * Registered routes:
 * <ul>
 *   <li>GET /{index} - Full index metadata</li>
 *   <li>GET /{index}/_aliases - Aliases only</li>
 *   <li>GET /{index}/_mappings - Mappings only</li>
 *   <li>GET /{index}/_settings - Settings only</li>
 * </ul>
 * <p>
 * Requirements: 2.1, 2.2, 2.3, 2.4, 4.3, 4.4
 */
public class IndexMetadataHandler implements RestHandler {

    private final MetadataReaderService service;
    private final String defaultRegion;
    private final String defaultEndpoint;

    public IndexMetadataHandler(MetadataReaderService service, String defaultRegion, String defaultEndpoint) {
        this.service = service;
        this.defaultRegion = defaultRegion;
        this.defaultEndpoint = defaultEndpoint;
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
        String path = ctx.queryParam("path");
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Missing required query parameter: path");
        }

        String region = ctx.queryParam("region");
        String endpoint = ctx.queryParam("endpoint");
        if (region == null) region = defaultRegion;
        if (endpoint == null) endpoint = defaultEndpoint;

        IndexMetadataModel metadata;
        try (MetadataSource source = MetadataReaderService.createSource(path, region, endpoint)) {
            metadata = service.readMetadata(source, path);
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
