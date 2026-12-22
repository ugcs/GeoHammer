package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class MergeLineWithNext extends McpTool {

    private final Api api;

    public MergeLineWithNext(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "merge_line_with_next";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Merge a survey line with the following line. Supports undo. Returns the summary of the file "
                + "after the change, the same as {{get_file_summary}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "line_index", "integer",
                "Line index to merge with the following line, see {{list_lines}}.");
        McpAssemblers.addRequired(schema, "line_index");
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
        int lineIndex = McpAssemblers.requireInt(args, "line_index");
        file.mergeLineWithNext(lineIndex);
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
