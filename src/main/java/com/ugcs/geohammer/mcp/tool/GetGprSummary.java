package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetGprSummary extends McpTool {

    private final Api api;

    public GetGprSummary(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_gpr_summary";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Summary of an open GPR (ground penetrating radar) file. A GPR file is a sequence of traces; "
                + "each trace is a column of amplitude samples along the time/depth axis recorded at one surface "
                + "position. Returns num_traces, num_samples (samples per trace), sample_interval_nanos, the depth "
                + "scale (air_sample_length and soil_sample_length: meters per sample in air and in soil; "
                + "air_sample_density: samples per meter in air) and background_removed. For the name, template, "
                + "line count and unsaved status of the file use {{get_file_summary}}. Fails for a file whose type "
                + "in {{list_files}} is not \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        return McpAssemblers.text(McpAssemblers.gprSummary(file.getGprSummary()));
    }
}
