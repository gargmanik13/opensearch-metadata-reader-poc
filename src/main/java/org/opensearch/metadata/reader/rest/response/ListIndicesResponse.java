/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - List Indices Response
 */

package org.opensearch.metadata.reader.rest.response;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.metadata.reader.remote.manifest.ManifestIndices;
import org.opensearch.metadata.reader.rest.format.Table;
import org.opensearch.metadata.reader.rest.format.Tabulatable;

import java.io.IOException;

/**
 * Response for the list indices endpoint.
 */
public class ListIndicesResponse implements ToXContentObject, Tabulatable {

    private final ManifestIndices manifest;

    public ListIndicesResponse(ManifestIndices manifest) {
        this.manifest = manifest;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.startArray("indices");
        for (ManifestIndices.IndexEntry entry : manifest.indices()) {
            builder.startObject();
            builder.field("index", entry.indexName());
            builder.field("uuid", entry.indexUUID());
            builder.endObject();
        }
        builder.endArray();
        builder.endObject();
        return builder;
    }

    @Override
    public Table toTable() {
        Table table = new Table();
        table.startHeaders();
        table.addCell("index", "alias:i;desc:index name");
        table.addCell("uuid", "alias:u;desc:index uuid");
        table.endHeaders();

        for (ManifestIndices.IndexEntry entry : manifest.indices()) {
            table.startRow();
            table.addCell(entry.indexName());
            table.addCell(entry.indexUUID());
            table.endRow();
        }
        return table;
    }
}
