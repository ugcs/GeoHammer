package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.Line;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class ListLines extends McpTool {

    private final Api api;

    public ListLines(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "list_lines";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "List survey lines of an open file. Returns for each line its index and its range of value "
                + "indices: start, end (exclusive) and count.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        ArrayNode result = McpAssemblers.newArrayNode();
        for (Line line : file.listLines()) {
            result.add(McpAssemblers.line(line));
        }
        return McpAssemblers.text(result);
    }
}
