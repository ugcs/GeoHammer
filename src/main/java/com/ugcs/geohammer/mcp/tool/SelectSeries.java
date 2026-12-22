package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class SelectSeries extends McpTool {

    private final Api api;

    public SelectSeries(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "select_series";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Select a data series in the GeoHammer UI: scrolls to the file chart and highlights the series. "
                + "Returns the summary of the series, the same as {{get_series_summary}}, where it is now "
                + "selected. Fails for a file whose type in {{list_files}} is \"gpr\".");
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
        series.select();
        return McpAssemblers.text(McpAssemblers.seriesSummary(series.getSummary()));
    }
}
