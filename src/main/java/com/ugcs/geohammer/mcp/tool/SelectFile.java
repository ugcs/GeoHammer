package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class SelectFile extends McpTool {

    private final Api api;

    public SelectFile(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "select_file";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Select a file in the GeoHammer UI: scrolls its chart into view and makes it the active file. "
                + "Returns the summary of the file, the same as {{get_file_summary}}, where it is now selected.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        file.select();
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
