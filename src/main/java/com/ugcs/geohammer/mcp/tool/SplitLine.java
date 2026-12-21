package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class SplitLine extends McpTool {

    private final Api api;

    public SplitLine(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "split_line";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Split (cut) a survey line into two at the given value index; the value becomes the start of a "
                + "new line. Supports undo. Returns the summary of the file after the change, the same as "
                + "{{get_file_summary}}; see the resulting lines with {{list_lines}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "value_index", "integer", "Value index where the line is cut.");
        McpAssemblers.addRequired(schema, "value_index");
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
        int valueIndex = McpAssemblers.requireInt(args, "value_index");
        file.splitLine(valueIndex);
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
