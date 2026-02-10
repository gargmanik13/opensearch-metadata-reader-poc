/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.rest;

import io.javalin.Javalin;
import io.javalin.http.Context;
import org.opensearch.metadata.reader.output.JsonOutputFormatter;
import org.opensearch.metadata.reader.reader.MetadataReaderException;
import org.opensearch.metadata.reader.reader.MetadataReaderService;
import org.opensearch.metadata.reader.reader.MetadataSource;
import org.opensearch.metadata.index.model.AliasMetadataModel;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.index.model.MappingMetadataModel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.util.HashMap;
import java.util.Map;

/**
 * REST API server for reading index metadata.
 */
public class MetadataReaderServer {
    
    private static final ObjectMapper PRETTY_MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final ObjectMapper COMPACT_MAPPER = new ObjectMapper();

    private final int port;
    private final String defaultRegion;
    private final String defaultEndpoint;
    private final MetadataReaderService service;
    private final JsonOutputFormatter jsonFormatter;
    private Javalin app;

    public MetadataReaderServer(int port, String defaultRegion, String defaultEndpoint) {
        this.port = port;
        this.defaultRegion = defaultRegion;
        this.defaultEndpoint = defaultEndpoint;
        this.service = new MetadataReaderService();
        this.jsonFormatter = new JsonOutputFormatter();
    }

    public void start() {
        app = Javalin.create(config -> {
            config.showJavalinBanner = false;
        });

        // Health check
        app.get("/health", ctx -> {
            ctx.json(Map.of("status", "healthy", "service", "metadata-reader"));
        });

        // Full metadata
        app.get("/api/metadata", this::handleMetadata);

        // Aliases only
        app.get("/api/metadata/aliases", this::handleAliases);

        // Mappings only
        app.get("/api/metadata/mappings", this::handleMappings);

        // Settings only
        app.get("/api/metadata/settings", this::handleSettings);

        // Basic info only
        app.get("/api/metadata/info", this::handleInfo);

        app.start(port);
    }

    public void stop() {
        if (app != null) {
            app.stop();
        }
    }

    private void handleMetadata(Context ctx) {
        String path = ctx.queryParam("path");
        if (path == null || path.isEmpty()) {
            ctx.status(400).json(Map.of("error", "Missing required parameter: path"));
            return;
        }

        try {
            IndexMetadataModel model = readMetadata(ctx, path);
            ctx.contentType(jsonFormatter.contentType());
            ctx.result(jsonFormatter.format(model));
        } catch (MetadataReaderException e) {
            ctx.status(500).json(Map.of("error", e.getMessage()));
        }
    }

    private void handleAliases(Context ctx) {
        String path = ctx.queryParam("path");
        if (path == null || path.isEmpty()) {
            ctx.status(400).json(Map.of("error", "Missing required parameter: path"));
            return;
        }

        try {
            IndexMetadataModel model = readMetadata(ctx, path);
            Map<String, Object> result = new HashMap<>();
            result.put("index", model.index());
            
            Map<String, Object> aliases = new HashMap<>();
            if (model.aliases() != null) {
                for (Map.Entry<String, AliasMetadataModel> entry : model.aliases().entrySet()) {
                    Map<String, Object> aliasInfo = new HashMap<>();
                    AliasMetadataModel alias = entry.getValue();
                    if (alias.indexRouting() != null) aliasInfo.put("indexRouting", alias.indexRouting());
                    if (alias.searchRouting() != null) aliasInfo.put("searchRouting", alias.searchRouting());
                    if (alias.writeIndex() != null) aliasInfo.put("writeIndex", alias.writeIndex());
                    if (alias.isHidden() != null) aliasInfo.put("isHidden", alias.isHidden());
                    if (alias.filter() != null) aliasInfo.put("hasFilter", true);
                    aliases.put(entry.getKey(), aliasInfo);
                }
            }
            result.put("aliases", aliases);
            jsonResponse(ctx, result);
        } catch (MetadataReaderException e) {
            ctx.status(500).json(Map.of("error", e.getMessage()));
        }
    }

    private void handleMappings(Context ctx) {
        String path = ctx.queryParam("path");
        if (path == null || path.isEmpty()) {
            ctx.status(400).json(Map.of("error", "Missing required parameter: path"));
            return;
        }

        try {
            IndexMetadataModel model = readMetadata(ctx, path);
            Map<String, Object> result = new HashMap<>();
            result.put("index", model.index());
            
            Map<String, Object> mappings = new HashMap<>();
            if (model.mappings() != null) {
                for (Map.Entry<String, MappingMetadataModel> entry : model.mappings().entrySet()) {
                    Map<String, Object> mappingInfo = new HashMap<>();
                    MappingMetadataModel mapping = entry.getValue();
                    mappingInfo.put("type", mapping.type());
                    mappingInfo.put("routingRequired", mapping.routingRequired());
                    mappingInfo.put("hasSource", mapping.source() != null);
                    mappings.put(entry.getKey(), mappingInfo);
                }
            }
            result.put("mappings", mappings);
            jsonResponse(ctx, result);
        } catch (MetadataReaderException e) {
            ctx.status(500).json(Map.of("error", e.getMessage()));
        }
    }

    private void handleSettings(Context ctx) {
        String path = ctx.queryParam("path");
        if (path == null || path.isEmpty()) {
            ctx.status(400).json(Map.of("error", "Missing required parameter: path"));
            return;
        }

        try {
            IndexMetadataModel model = readMetadata(ctx, path);
            Map<String, Object> result = new HashMap<>();
            result.put("index", model.index());
            
            if (model.settings() != null && model.settings().getSettings() != null) {
                result.put("settings", model.settings().getSettings());
            } else {
                result.put("settings", Map.of());
            }
            jsonResponse(ctx, result);
        } catch (MetadataReaderException e) {
            ctx.status(500).json(Map.of("error", e.getMessage()));
        }
    }

    private void handleInfo(Context ctx) {
        String path = ctx.queryParam("path");
        if (path == null || path.isEmpty()) {
            ctx.status(400).json(Map.of("error", "Missing required parameter: path"));
            return;
        }

        try {
            IndexMetadataModel model = readMetadata(ctx, path);
            Map<String, Object> result = new HashMap<>();
            result.put("index", model.index());
            result.put("state", model.state() == 0 ? "open" : "close");
            result.put("version", model.version());
            result.put("mappingVersion", model.mappingVersion());
            result.put("settingsVersion", model.settingsVersion());
            result.put("aliasesVersion", model.aliasesVersion());
            result.put("routingNumShards", model.routingNumShards());
            result.put("isSystem", model.isSystem());
            result.put("numberOfAliases", model.aliases() != null ? model.aliases().size() : 0);
            result.put("numberOfMappings", model.mappings() != null ? model.mappings().size() : 0);
            jsonResponse(ctx, result);
        } catch (MetadataReaderException e) {
            ctx.status(500).json(Map.of("error", e.getMessage()));
        }
    }

    private IndexMetadataModel readMetadata(Context ctx, String path) {
        String region = ctx.queryParam("region");
        String endpoint = ctx.queryParam("endpoint");
        
        // Use defaults if not provided
        if (region == null) region = defaultRegion;
        if (endpoint == null) endpoint = defaultEndpoint;
        
        try (MetadataSource source = MetadataReaderService.createSource(path, region, endpoint)) {
            return service.readMetadata(source, path);
        } catch (Exception e) {
            throw new MetadataReaderException("Failed to read metadata: " + e.getMessage(), e);
        }
    }
    
    /**
     * Writes JSON response with optional pretty printing.
     * Use ?pretty or ?pretty=true for formatted output.
     */
    private void jsonResponse(Context ctx, Object data) {
        ctx.contentType("application/json");
        String pretty = ctx.queryParam("pretty");
        try {
            if (pretty != null && (pretty.isEmpty() || "true".equalsIgnoreCase(pretty))) {
                ctx.result(PRETTY_MAPPER.writeValueAsString(data));
            } else {
                ctx.result(COMPACT_MAPPER.writeValueAsString(data));
            }
        } catch (Exception e) {
            ctx.json(data); // fallback to Javalin's default
        }
    }
}
