package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class CropGprSamples extends McpTool {

    private final Api api;

    public CropGprSamples(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "crop_gpr_samples";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Crop the sample (time/depth) range of an open GPR file: keeps samples [start, start + count) "
                + "of every trace and discards the rest. Use to cut away ringing at the top or noise below the "
                + "depth of interest. Supports undo. Returns the summary of the file after the change, the same as "
                + "{{get_gpr_summary}}, with the resulting num_samples. Fails for a file whose type in "
                + "{{list_files}} is not \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "start", "integer", "First sample index to keep, 0-based.");
        McpAssemblers.addProperty(schema, "count", "integer", "Number of samples to keep.");
        McpAssemblers.addRequired(schema, "start", "count");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    protected boolean modifiesFiles() {
        return true;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        int start = McpAssemblers.requireInt(args, "start");
        int count = McpAssemblers.requireInt(args, "count");
        file.cropGprSamples(start, count);
        return McpAssemblers.text(McpAssemblers.gprSummary(file.getGprSummary()));
    }
}
