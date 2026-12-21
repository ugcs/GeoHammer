package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;

public class SetSeriesValues extends McpTool {

    private final Api api;

    public SetSeriesValues(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "set_series_values";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Write values into a data series of an open data file starting at the given index. Values must "
                + "be numbers or nulls. Fails for a read-only series (read_only in {{get_series_summary}}): only "
                + "{{import_csv}} overwrites one. Meant for small edits of up to a few hundred values; for "
                + "whole-series or whole-file results use {{export_csv}}, process the CSV locally and load it back "
                + "with {{import_csv}} instead of passing values through this tool. The change is shown in the app "
                + "immediately, supports undo and marks the file as unsaved. Returns the summary of the series, "
                + "the same as {{get_series_summary}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Series (column) name.");
        McpAssemblers.addProperty(schema, "start", "integer", "Index of the first value to write, default 0.");
        ObjectNode values = McpAssemblers.addProperty(schema, "values", "array", "Values to write.");
        values.putObject("items").putArray("type").add("number").add("null");
        McpAssemblers.addRequired(schema, "series", "values");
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

        List<Number> values = McpAssemblers.getNumbers(args, "values");
        if (Nulls.isNullOrEmpty(values)) {
            throw new IllegalArgumentException("values must be a non-empty array of numbers or nulls");
        }

        int start = McpAssemblers.getInt(args, "start", 0);
        series.setValues(values, start);

        return McpAssemblers.text(McpAssemblers.seriesSummary(series.getSummary()));
    }
}
