/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Index Mappings Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.index.model.MappingMetadataModel;

import java.io.IOException;

/**
 * Response object for GET /{index}/_mappings endpoint.
 * Implements ToXContentObject to serialize only the mappings section.
 * <p>
 * Serializes as:
 * <pre>
 * {
 *   "index-name": {
 *     "mappings": { ... }
 *   }
 * }
 * </pre>
 * <p>
 * Delegates to MappingMetadataModel.toXContent for consistent serialization.
 * Null or empty optional fields are omitted from the output rather than including null values.
 */
public class IndexMappingsResponse implements ToXContentObject {

    private final IndexMetadataModel metadata;

    /**
     * Creates a new IndexMappingsResponse.
     *
     * @param metadata the index metadata model to serialize
     */
    public IndexMappingsResponse(IndexMetadataModel metadata) {
        this.metadata = metadata;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.startObject(metadata.index());
        {
            // Serialize mappings - delegate to MappingMetadataModel.toXContent
            builder.startObject("mappings");
            if (metadata.mappings() != null && !metadata.mappings().isEmpty()) {
                for (MappingMetadataModel mapping : metadata.mappings().values()) {
                    mapping.toXContent(builder, params);
                }
            }
            builder.endObject();
        }
        builder.endObject();
        builder.endObject();
        return builder;
    }

    /**
     * Returns the underlying index metadata model.
     *
     * @return the index metadata model
     */
    public IndexMetadataModel getMetadata() {
        return metadata;
    }
}
