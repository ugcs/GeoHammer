package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;

public class AddMarks extends McpTool {

    private final Api api;

    public AddMarks(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "add_marks";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Place marks (flags) at the given value indices of an open file; for a GPR file a value index is "
                + "a trace index. Marks are shown as flags on the chart and map and are saved with the file. In a "
                + "data file the Mark series returned by the read tools reflects them immediately (1 for a marked "
                + "value, 0 otherwise). Indices where a mark already exists and indices outside the file are "
                + "skipped. Returns num_added, the number of marks placed.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addArrayProperty(schema, "indices", "integer",
                "Value indices to place marks at.");
        McpAssemblers.addRequired(schema, "indices");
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
        List<Integer> indices = McpAssemblers.getInts(args, "indices");
        if (Nulls.isNullOrEmpty(indices)) {
            throw new IllegalArgumentException("indices must be a non-empty array of value indices");
        }
        int numAdded = file.addMarks(indices);
        ObjectNode result = McpAssemblers.newNode();
        result.put("num_added", numAdded);
        return McpAssemblers.text(result);
    }
}
