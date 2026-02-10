/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Index Aliases Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.metadata.index.model.AliasMetadataModel;
import org.opensearch.metadata.index.model.IndexMetadataModel;

import java.io.IOException;

/**
 * Response object for GET /{index}/_aliases endpoint.
 * Implements ToXContentObject to serialize only the aliases section.
 * <p>
 * Serializes as:
 * <pre>
 * {
 *   "index-name": {
 *     "aliases": { ... }
 *   }
 * }
 * </pre>
 * <p>
 * Delegates to AliasMetadataModel.toXContent for consistent serialization.
 * Null or empty optional fields are omitted from the output rather than including null values.
 */
public class IndexAliasesResponse implements ToXContentObject {

    private final IndexMetadataModel metadata;

    /**
     * Creates a new IndexAliasesResponse.
     *
     * @param metadata the index metadata model to serialize
     */
    public IndexAliasesResponse(IndexMetadataModel metadata) {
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
