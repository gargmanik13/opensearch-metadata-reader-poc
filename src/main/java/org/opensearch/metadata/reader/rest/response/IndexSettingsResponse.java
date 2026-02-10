/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Index Settings Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.metadata.index.model.IndexMetadataModel;

import java.io.IOException;

/**
 * Response object for GET /{index}/_settings endpoint.
 * Implements ToXContentObject to serialize only the settings section.
 * <p>
 * Serializes as:
 * <pre>
 * {
 *   "index-name": {
 *     "settings": { ... }
 *   }
 * }
 * </pre>
 * <p>
 * Delegates to SettingsModel.toXContent for consistent serialization.
 * Null or empty optional fields are omitted from the output rather than including null values.
 */
public class IndexSettingsResponse implements ToXContentObject {

    private final IndexMetadataModel metadata;

    /**
     * Creates a new IndexSettingsResponse.
     *
     * @param metadata the index metadata model to serialize
     */
    public IndexSettingsResponse(IndexMetadataModel metadata) {
        this.metadata = metadata;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.startObject(metadata.index());
        {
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
