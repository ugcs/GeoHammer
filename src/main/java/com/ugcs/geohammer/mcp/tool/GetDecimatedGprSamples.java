package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GprSummary;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class GetDecimatedGprSamples extends McpTool {

    public static final int DEFAULT_TRACE_BUCKETS = 200;

    public static final int MAX_TRACE_BUCKETS = 500;

    public static final int DEFAULT_SAMPLE_BUCKETS = 200;

    public static final int MAX_SAMPLE_BUCKETS = 500;

    private final Api api;

    public GetDecimatedGprSamples(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_decimated_gpr_samples";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Read a window of GPR trace amplitudes as a 2D array, decimated by averaging to at most "
                + "num_trace_buckets x num_sample_buckets cells. Returns trace_range and sample_range, the window "
                + "that was read, cut at the file dimensions (start, end exclusive, count), trace_bucket_size, "
                + "sample_bucket_size and gpr_samples. Row i of gpr_samples covers trace_bucket_size traces "
                + "starting at trace index trace_range.start + i * trace_bucket_size; value j of a row covers "
                + "sample_bucket_size samples starting at sample index sample_range.start + j * "
                + "sample_bucket_size. A cell that has no samples is null. Use {{get_gpr_summary}} first for the "
                + "file dimensions. Fails for a file whose type in {{list_files}} is not \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "trace_start", "integer", "First trace index, 0-based, default 0.");
        McpAssemblers.addProperty(schema, "trace_count", "integer", "Number of traces to cover, default all.");
        McpAssemblers.addProperty(schema, "sample_start", "integer", "First sample index, 0-based, default 0.");
        McpAssemblers.addProperty(schema, "sample_count", "integer", "Number of samples to cover, default all.");
        McpAssemblers.addProperty(schema, "num_trace_buckets", "integer",
                "Maximum rows in the result, default " + DEFAULT_TRACE_BUCKETS
                        + ", maximum " + MAX_TRACE_BUCKETS + ".");
        McpAssemblers.addProperty(schema, "num_sample_buckets", "integer",
                "Maximum columns in the result, default " + DEFAULT_SAMPLE_BUCKETS
                        + ", maximum " + MAX_SAMPLE_BUCKETS + ".");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        GprSummary gprSummary = file.getGprSummary();
        int numTraces = gprSummary.numTraces();
        int numSamples = gprSummary.numSamples();

        int traceStart = McpAssemblers.getInt(args, "trace_start", 0);
        int traceCount = McpAssemblers.getInt(args, "trace_count", Integer.MAX_VALUE);
        traceStart = Math.clamp(traceStart, 0, numTraces);
        traceCount = Math.clamp(traceCount, 0, numTraces - traceStart);
        ValueRange traceRange = new ValueRange(traceStart, traceStart + traceCount);

        int sampleStart = McpAssemblers.getInt(args, "sample_start", 0);
        int sampleCount = McpAssemblers.getInt(args, "sample_count", Integer.MAX_VALUE);
        sampleStart = Math.clamp(sampleStart, 0, numSamples);
        sampleCount = Math.clamp(sampleCount, 0, numSamples - sampleStart);
        ValueRange sampleRange = new ValueRange(sampleStart, sampleStart + sampleCount);

        int numTraceBuckets = McpAssemblers.getInt(args, "num_trace_buckets", DEFAULT_TRACE_BUCKETS);
        numTraceBuckets = Math.clamp(numTraceBuckets, 1, MAX_TRACE_BUCKETS);
        int traceBucketSize = Math.max(1, (int) Math.ceil((double) traceRange.size() / numTraceBuckets));

        int numSampleBuckets = McpAssemblers.getInt(args, "num_sample_buckets", DEFAULT_SAMPLE_BUCKETS);
        numSampleBuckets = Math.clamp(numSampleBuckets, 1, MAX_SAMPLE_BUCKETS);
        int sampleBucketSize = Math.max(1, (int) Math.ceil((double) sampleRange.size() / numSampleBuckets));

        List<List<Double>> gprSamples = file.getDecimatedGprSamples(
                traceBucketSize, sampleBucketSize, traceRange, sampleRange);

        ObjectNode result = McpAssemblers.newNode();
        result.set("trace_range", McpAssemblers.valueRange(traceRange));
        result.set("sample_range", McpAssemblers.valueRange(sampleRange));
        result.put("trace_bucket_size", traceBucketSize);
        result.put("sample_bucket_size", sampleBucketSize);
        result.set("gpr_samples", McpAssemblers.gprSamples(gprSamples));
        return McpAssemblers.text(result);
    }
}
