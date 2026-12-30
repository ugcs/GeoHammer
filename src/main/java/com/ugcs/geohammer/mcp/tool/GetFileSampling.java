package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetFileSampling extends McpTool {

    private final Api api;

    public GetFileSampling(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_file_sampling";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Sampling of an open file in time: start_time and end_time (ISO 8601, UTC), duration_seconds, "
                + "sample_rate "
                + "in Hz (values per second), position_rate in Hz (position updates per second) and "
                + "samples_per_position (values per position update). Positions usually come at a lower rate than "
                + "values and are repeated in between: a position update is a value with a position different from "
                + "the previous one. A rate that cannot be computed is left out. Reads every value of the file. "
                + "Fails for a file without timestamps.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        FileSampling sampling = file.getSampling();
        if (sampling == null) {
            throw new IllegalArgumentException("File has no timestamps");
        }
        return McpAssemblers.text(McpAssemblers.fileSampling(sampling));
    }
}
