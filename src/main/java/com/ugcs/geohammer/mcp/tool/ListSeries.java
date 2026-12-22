package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class ListSeries extends McpTool {

    private final Api api;

    public ListSeries(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "list_series";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "List data series (columns) of an open data file. Returns for each series: name, semantic (the "
                + "role of the series, if it has one), unit, description (what the series measures, if the file "
                + "template defines it), visible (shown in the chart), read_only and selected (selected in the "
                + "chart). Read the descriptions before interpreting or processing the data.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        ArrayNode result = McpAssemblers.newArrayNode();
        for (Api.SeriesApi series : file.listSeries()) {
            result.add(McpAssemblers.seriesSummary(series.getSummary()));
        }
        return McpAssemblers.text(result);
    }
}
