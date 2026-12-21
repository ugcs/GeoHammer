package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetSeriesSummary extends McpTool {

    private final Api api;

    public GetSeriesSummary(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_series_summary";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Summary of a data series, the same as its entry in {{list_series}}: name, semantic, unit, "
                + "description, visible, read_only and selected. For the statistics of the series values use "
                + "{{get_series_stats}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Series (column) name.");
        McpAssemblers.addRequired(schema, "series");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));
        return McpAssemblers.text(McpAssemblers.seriesSummary(series.getSummary()));
    }
}
