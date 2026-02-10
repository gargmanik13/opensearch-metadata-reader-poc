/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Get Index Metadata Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.metadata.index.model.AliasMetadataModel;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.index.model.MappingMetadataModel;

import java.io.IOException;

/**
 * Response object for GET /{index} endpoint.
 * Implements ToXContentObject to match OpenSearch's GetIndexResponse output structure.
 * <p>
 * Serializes as:
 * <pre>
 * {
 *   "index-name": {
 *     "aliases": { ... },
 *     "mappings": { ... },
 *     "settings": { ... }
 *   }
 * }
 * </pre>
 * <p>
 * Delegates to model classes' toXContent methods for consistent serialization.
 * Null or empty optional fields are omitted from the output rather than including null values.
 */
public class GetIndexMetadataResponse implements ToXContentObject {

    private final IndexMetadataModel metadata;

    /**
     * Creates a new GetIndexMetadataResponse.
     *
     * @param metadata the index metadata model to serialize
     */
    public GetIndexMetadataResponse(IndexMetadataModel metadata) {
        this.metadata = metadata;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.startObject(metadata.index());
        {
            // Serialize aliases - delegate to AliasMetadataModel.toXContent
            builder.startObject("aliases");
            if (metadata.aliases() != null && !metadata.aliases().isEmpty()) {
                for (AliasMetadataModel alias : metadata.aliases().values()) {
                    alias.toXContent(builder, params);
                }
            }
            builder.endObject();

            // Serialize mappings - delegate to MappingMetadataModel.toXContent
            builder.startObject("mappings");
            if (metadata.mappings() != null && !metadata.mappings().isEmpty()) {
                for (MappingMetadataModel mapping : metadata.mappings().values()) {
                    mapping.toXContent(builder, params);
                }
            }
            builder.endObject();

            // Serialize settings - delegate to SettingsModel.toXContent
            builder.startObject("settings");
            if (metadata.settings() != null) {
                metadata.settings().toXContent(builder, params);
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
