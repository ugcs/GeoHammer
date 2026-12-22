package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.Aggregation;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;

public class GetDecimatedSeriesValues extends McpTool {

    public static final int DEFAULT_BUCKETS = 1000;

    public static final int MAX_BUCKETS = 10000;

    private final Api api;

    public GetDecimatedSeriesValues(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_decimated_series_values";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Read one or more data series aligned and decimated to at most num_buckets buckets. Use for "
                + "overview reads of large files instead of paging {{get_series_values}}. Returns range, the "
                + "values covered (start, end exclusive, count), cut at the file bounds, bucket_size and "
                + "values: an array of buckets for each series name. Bucket i aggregates bucket_size consecutive "
                + "values starting at value index range.start + i * bucket_size. This is a decimated overview, "
                + "never a full-resolution read: when the analysis needs every value (line detection, "
                + "cross-correlation, lag estimation), use {{export_csv}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addArrayProperty(schema, "series", "string", "Series names to read.");
        McpAssemblers.addProperty(schema, "start", "integer", "Index of the first value, default 0.");
        McpAssemblers.addProperty(schema, "count", "integer", "Number of values to cover, default all.");
        McpAssemblers.addProperty(schema, "num_buckets", "integer",
                "Maximum buckets per series, default " + DEFAULT_BUCKETS + ", maximum " + MAX_BUCKETS + ".");
        McpAssemblers.addEnumProperty(schema, "aggregate", List.of("mean", "min", "max", "first"),
                "Bucket aggregate: mean (default), min, max or first.");
        McpAssemblers.addRequired(schema, "series");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        List<String> seriesNames = McpAssemblers.getStrings(args, "series");
        if (Nulls.isNullOrEmpty(seriesNames)) {
            throw new IllegalArgumentException("series must be a non-empty array of series names");
        }

        int start = McpAssemblers.getInt(args, "start", 0);
        int count = McpAssemblers.getInt(args, "count", Integer.MAX_VALUE);
        int numBuckets = McpAssemblers.getInt(args, "num_buckets", DEFAULT_BUCKETS);
        numBuckets = Math.clamp(numBuckets, 1, MAX_BUCKETS);
        ValueRange range = file.getValueRange(start, count);
        int bucketSize = Math.max(1, (int) Math.ceil((double) range.size() / numBuckets));
        String aggregate = McpAssemblers.getString(args, "aggregate", "mean");
        Aggregation aggregation = McpAssemblers.toAggregation(aggregate);

        ObjectNode result = McpAssemblers.newNode();
        result.set("range", McpAssemblers.valueRange(range));
        result.put("bucket_size", bucketSize);
        ObjectNode values = result.putObject("values");
        for (String seriesName : seriesNames) {
            Api.SeriesApi series = file.getSeries(seriesName);
            List<Double> decimatedValues = series.getDecimatedValues(bucketSize, aggregation, range);
            values.set(series.getName(), McpAssemblers.seriesValues(decimatedValues));
        }
        return McpAssemblers.text(result);
    }
}
