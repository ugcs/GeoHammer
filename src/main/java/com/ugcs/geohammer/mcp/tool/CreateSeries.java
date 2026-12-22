package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class CreateSeries extends McpTool {

    private final Api api;

    public CreateSeries(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "create_series";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Create a new data series (column) in an open data file, optionally filling initial values "
                + "starting from index 0. Pass initial values only for small series; to add a series computed from "
                + "the full data, use {{export_csv}}, add a column locally and load it with {{import_csv}}, which "
                + "creates the series. The series is shown on the chart and supports undo. Returns the summary of "
                + "the created series, the same as {{get_series_summary}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Name of the series to create.");
        McpAssemblers.addProperty(schema, "unit", "string", "Optional measurement unit of the series.");
        ObjectNode initValues = McpAssemblers.addProperty(schema, "values", "array",
                "Optional initial values, set starting from index 0.");
        initValues.putObject("items").putArray("type").add("number").add("null");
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
        String seriesName = McpAssemblers.requireString(args, "series");
        String unit = McpAssemblers.getString(args, "unit");
        List<Number> values = McpAssemblers.getNumbers(args, "values");
        Api.SeriesApi series = file.createSeries(seriesName, unit, values);
        return McpAssemblers.text(McpAssemblers.seriesSummary(series.getSummary()));
    }
}
