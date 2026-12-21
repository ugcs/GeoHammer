package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetChartImage extends McpTool {

    private final Api api;

    public GetChartImage(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_chart_image";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Screenshot of the chart of an open file as shown in the GeoHammer UI. Returns the image and "
                + "file_summary, the summary of the file as in {{get_file_summary}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        ObjectNode result = McpAssemblers.newNode();
        result.set("file_summary", McpAssemblers.fileSummary(file.getSummary()));
        return McpAssemblers.textWithImage(result, file.getChartImage());
    }
}
