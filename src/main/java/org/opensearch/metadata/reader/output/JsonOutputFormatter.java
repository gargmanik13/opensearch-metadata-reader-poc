/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.opensearch.metadata.index.model.AliasMetadataModel;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.index.model.MappingMetadataModel;

import java.util.Map;

/**
 * Formats IndexMetadataModel as pretty-printed JSON.
 */
public class JsonOutputFormatter {

    private final ObjectMapper mapper;

    public JsonOutputFormatter() {
        this.mapper = new ObjectMapper();
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
    }

    /**
     * Formats the IndexMetadataModel as a JSON string.
     *
     * @param model the model to format
     * @return formatted JSON string
     */
    public String format(IndexMetadataModel model) {
        try {
            ObjectNode root = mapper.createObjectNode();
            
            // Basic info
            root.put("index", model.index());
            root.put("version", model.version());
            root.put("mappingVersion", model.mappingVersion());
            root.put("settingsVersion", model.settingsVersion());
            root.put("aliasesVersion", model.aliasesVersion());
            root.put("state", model.state() == 0 ? "open" : "close");
            root.put("routingNumShards", model.routingNumShards());
            root.put("isSystem", model.isSystem());

            
            // Settings
            if (model.settings() != null && model.settings().getSettings() != null) {
                ObjectNode settingsNode = mapper.createObjectNode();
                for (Map.Entry<String, Object> entry : model.settings().getSettings().entrySet()) {
                    settingsNode.put(entry.getKey(), String.valueOf(entry.getValue()));
                }
                root.set("settings", settingsNode);
            }
            
            // Aliases
            if (model.aliases() != null && !model.aliases().isEmpty()) {
                ObjectNode aliasesNode = mapper.createObjectNode();
                for (Map.Entry<String, AliasMetadataModel> entry : model.aliases().entrySet()) {
                    ObjectNode aliasNode = mapper.createObjectNode();
                    AliasMetadataModel alias = entry.getValue();
                    if (alias.indexRouting() != null) {
                        aliasNode.put("indexRouting", alias.indexRouting());
                    }
                    if (alias.searchRouting() != null) {
                        aliasNode.put("searchRouting", alias.searchRouting());
                    }
                    if (alias.writeIndex() != null) {
                        aliasNode.put("writeIndex", alias.writeIndex());
                    }
                    if (alias.isHidden() != null) {
                        aliasNode.put("isHidden", alias.isHidden());
                    }
                    aliasesNode.set(entry.getKey(), aliasNode);
                }
                root.set("aliases", aliasesNode);
            }
            
            // Mappings
            if (model.mappings() != null && !model.mappings().isEmpty()) {
                ObjectNode mappingsNode = mapper.createObjectNode();
                for (Map.Entry<String, MappingMetadataModel> entry : model.mappings().entrySet()) {
                    MappingMetadataModel mapping = entry.getValue();
                    try {
                        byte[] sourceBytes = mapping.source().compressedBytes();
                        ObjectNode mappingContent = (ObjectNode) mapper.readTree(sourceBytes);
                        mappingsNode.set(entry.getKey(), mappingContent);
                    } catch (Exception e) {
                        ObjectNode mappingNode = mapper.createObjectNode();
                        mappingNode.put("type", mapping.type());
                        mappingNode.put("routingRequired", mapping.routingRequired());
                        mappingNode.put("parseError", e.getMessage());
                        mappingsNode.set(entry.getKey(), mappingNode);
                    }
                }
                root.set("mappings", mappingsNode);
            }
            
            // Primary terms
            if (model.primaryTerms() != null && model.primaryTerms().length > 0) {
                ArrayNode termsNode = mapper.createArrayNode();
                for (long term : model.primaryTerms()) {
                    termsNode.add(term);
                }
                root.set("primaryTerms", termsNode);
            }
            
            // In-sync allocation IDs
            if (model.inSyncAllocationIds() != null && !model.inSyncAllocationIds().isEmpty()) {
                ObjectNode allocNode = mapper.createObjectNode();
                for (Map.Entry<Integer, java.util.Set<String>> entry : model.inSyncAllocationIds().entrySet()) {
                    ArrayNode idsNode = mapper.createArrayNode();
                    for (String id : entry.getValue()) {
                        idsNode.add(id);
                    }
                    allocNode.set(String.valueOf(entry.getKey()), idsNode);
                }
                root.set("inSyncAllocationIds", allocNode);
            }
            
            // Context
            if (model.context() != null) {
                ObjectNode contextNode = mapper.createObjectNode();
                contextNode.put("name", model.context().name());
                if (model.context().version() != null) {
                    contextNode.put("version", model.context().version());
                }
                root.set("context", contextNode);
            }
            
            // Ingestion paused
            if (model.ingestionPaused() != null) {
                root.put("ingestionPaused", model.ingestionPaused());
            }
            
            // Note about unavailable fields
            root.put("_note", "rolloverInfos and customData require server module parsers and are not available in standalone mode");
            
            return mapper.writeValueAsString(root);
        } catch (Exception e) {
            return "{\"error\": \"Failed to format output: " + e.getMessage() + "\"}";
        }
    }

    /**
     * Returns the content type for this formatter.
     *
     * @return the JSON content type string
     */
    public String contentType() {
        return "application/json";
    }
}
