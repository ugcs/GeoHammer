package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class RemoveMarks extends McpTool {

    private final Api api;

    public RemoveMarks(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "remove_marks";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Remove marks (flags) from an open file. Removes all marks when indices are not specified; for a "
                + "GPR file a value index is a trace index. Returns num_removed, the number of marks removed.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addArrayProperty(schema, "indices", "integer",
                "Value indices to remove marks at; all marks are removed when omitted.");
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
        int numRemoved = indices != null
                ? file.removeMarks(indices)
                : file.removeAllMarks();
        ObjectNode result = McpAssemblers.newNode();
        result.put("num_removed", numRemoved);
        return McpAssemblers.text(result);
    }
}
