package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetSeriesStats extends McpTool {

    private final Api api;

    public GetSeriesStats(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_series_stats";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Statistics of a data series: the range of values covered, num_nulls, min, max, mean, stddev, "
                + "median and percentiles 1, 5, 25, 75, 95 and 99. When all the values are nulls, only the range "
                + "and num_nulls are returned. Scope to a value range or a single line with the optional "
                + "arguments. For the unit and the description of the series use {{get_series_summary}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Series (column) name.");
        McpAssemblers.addProperty(schema, "start", "integer", "Index of the first value, default 0.");
        McpAssemblers.addProperty(schema, "count", "integer", "Number of values, default all.");
        McpAssemblers.addProperty(schema, "line_index", "integer",
                "Line index to scope the stats to, overrides start and count.");
        McpAssemblers.addRequired(schema, "series");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));
        Integer lineIndex = McpAssemblers.getInt(args, "line_index");
        ValueRange range;
        if (lineIndex != null) {
            range = file.getLine(lineIndex).range();
        } else {
            int start = McpAssemblers.getInt(args, "start", 0);
            int count = McpAssemblers.getInt(args, "count", Integer.MAX_VALUE);
            range = file.getValueRange(start, count);
        }
        return McpAssemblers.text(McpAssemblers.seriesStats(series.getStats(range)));
    }
}
