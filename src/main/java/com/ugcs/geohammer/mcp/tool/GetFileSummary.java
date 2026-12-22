package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetFileSummary extends McpTool {

    private final Api api;

    public GetFileSummary(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_file_summary";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Summary of an open file, the same as its entry in {{list_files}}: name, path, type, "
                + "template_name, num_values, num_lines, num_series, version, unsaved, locked and selected. For "
                + "the time range, sample rate and position update rate of the file use {{get_file_sampling}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
