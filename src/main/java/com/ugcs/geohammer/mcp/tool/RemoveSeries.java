package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class RemoveSeries extends McpTool {

    private final Api api;

    public RemoveSeries(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "remove_series";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Remove a data series (column) and its values from an open data file. Read-only series "
                + "(positions, line numbers and other columns parsed from the source file) cannot be deleted. "
                + "Supports undo. Returns the summary of the file after the change, the same as "
                + "{{get_file_summary}}. Fails for a file whose type in {{list_files}} is \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Name of the series to delete.");
        McpAssemblers.addRequired(schema, "series");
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
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));
        series.remove();
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
