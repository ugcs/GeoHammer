package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetSeriesValues extends McpTool {

    private final Api api;

    public GetSeriesValues(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_series_values";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(), "Read values of a data series from an open data file. "
                + "Returns up to " + MAX_READ_COUNT + " values per call; "
                + "use start and count to page through the data. Returns range, the values that were read "
                + "(start, end exclusive, count), cut at the file bounds, and values. "
                + "Values are numbers; a value that is empty or not a number is null. "
                + "To analyse a whole large file, use {{export_csv}} instead of paging through it.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Series (column) name.");
        McpAssemblers.addProperty(schema, "start", "integer", "Index of the first value to read, default 0.");
        McpAssemblers.addProperty(schema, "count", "integer", "Number of values to read, default "
                + DEFAULT_READ_COUNT + ", maximum " + MAX_READ_COUNT + ".");
        McpAssemblers.addRequired(schema, "series");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));

        int start = McpAssemblers.getInt(args, "start", 0);
        int count = McpAssemblers.getInt(args, "count", DEFAULT_READ_COUNT);
        count = Math.min(count, MAX_READ_COUNT);
        ValueRange range = file.getValueRange(start, count);

        double[] seriesValues = series.getValues(range);

        ObjectNode result = McpAssemblers.newNode();
        result.set("range", McpAssemblers.valueRange(range));
        result.set("values", McpAssemblers.seriesValues(seriesValues));
        return McpAssemblers.text(result);
    }
}
