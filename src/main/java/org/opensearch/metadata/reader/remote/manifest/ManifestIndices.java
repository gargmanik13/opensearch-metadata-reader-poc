/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * OpenSearch Metadata Reader - Manifest Indices Model
 */

package org.opensearch.metadata.reader.remote.manifest;

import org.opensearch.common.xcontent.XContentType;
import org.opensearch.core.xcontent.DeprecationHandler;
import org.opensearch.core.xcontent.NamedXContentRegistry;
import org.opensearch.core.xcontent.XContentParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight model holding index entries parsed from a cluster metadata manifest.
 * Only extracts the {@code indices} array — all other manifest fields are ignored.
 */
public record ManifestIndices(List<IndexEntry> indices) {

    public record IndexEntry(String indexName, String indexUUID, String uploadedFilename) {}

    /**
     * Finds an index entry by name.
     *
     * @param indexName the index name to look up
     * @return the matching entry
     * @throws IllegalArgumentException if the index is not found
     */
    public IndexEntry findByName(String indexName) {
        return indices.stream()
            .filter(e -> e.indexName().equals(indexName))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "no such index [" + indexName + "]"
            ));
    }

    /**
     * Parses ManifestIndices from SMILE XContent bytes.
     * Extracts only the {@code indices} array, skipping all other fields.
     */
    public static ManifestIndices fromXContent(byte[] smileBytes) throws IOException {
        try (XContentParser parser = XContentType.SMILE.xContent()
                .createParser(NamedXContentRegistry.EMPTY, DeprecationHandler.IGNORE_DEPRECATIONS, smileBytes)) {

            List<IndexEntry> indices = new ArrayList<>();
            parser.nextToken(); // START_OBJECT

            while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
                String field = parser.currentName();
                parser.nextToken();

                if ("indices".equals(field)) {
                    indices = parseIndicesArray(parser);
                } else {
                    parser.skipChildren();
                }
            }
            return new ManifestIndices(indices);
        }
    }

    private static List<IndexEntry> parseIndicesArray(XContentParser parser) throws IOException {
        List<IndexEntry> entries = new ArrayList<>();
        // START_ARRAY
        while (parser.nextToken() != XContentParser.Token.END_ARRAY) {
            String name = null, uuid = null, filename = null;
            while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
                String field = parser.currentName();
                parser.nextToken();
                switch (field) {
                    case "index_name" -> name = parser.text();
                    case "index_uuid" -> uuid = parser.text();
                    case "uploaded_filename" -> filename = parser.text();
                    default -> parser.skipChildren();
                }
            }
            if (name != null && uuid != null && filename != null) {
                entries.add(new IndexEntry(name, uuid, filename));
            }
        }
        return entries;
    }
}
