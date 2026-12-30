package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;

public class CropToRanges extends McpTool {

    private final Api api;

    public CropToRanges(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "crop_to_ranges";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Keep only the given value index ranges of an open file; each range becomes a survey line, all "
                + "other values (turns, warm-up) are removed. Single atomic operation with one undo frame. Ranges "
                + "are [start, end) pairs in ascending order without overlaps; for a GPR file a value index is a "
                + "trace index. Returns the summary of the file after the change, the same as "
                + "{{get_file_summary}}; see the resulting lines with {{list_lines}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        ObjectNode ranges = McpAssemblers.addProperty(schema, "ranges", "array",
                "Value index ranges to keep as lines: [[start, end], ...], end is exclusive.");
        ObjectNode rangeItem = ranges.putObject("items");
        rangeItem.put("type", "array");
        rangeItem.putObject("items").put("type", "integer");
        McpAssemblers.addRequired(schema, "ranges");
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
        List<ValueRange> valueRanges = McpAssemblers.getValueRanges(args, "ranges");
        if (Nulls.isNullOrEmpty(valueRanges)) {
            throw new IllegalArgumentException("ranges must be a non-empty array of [start, end] pairs");
        }
        file.cropToRanges(valueRanges);
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
