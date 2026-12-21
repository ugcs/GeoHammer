package com.ugcs.geohammer.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

// Base of a single MCP tool: it declares its own name and schema and executes calls.
// Tool descriptions may reference other tools as {{tool_name}}; McpTools resolves
// those placeholders against the registry when the tool list is built.
public abstract class McpTool {

    public static final int DEFAULT_READ_COUNT = 1000;

    public static final int MAX_READ_COUNT = 10000;

    public abstract String getName();

    // full tool descriptor: name, description and inputSchema
    public abstract ObjectNode buildSchema();

    public abstract ObjectNode invoke(McpSession session, JsonNode args) throws Exception;

    // overridden by long-running tools that report progress and stop on cancellation
    public ObjectNode invoke(McpSession session, JsonNode args, McpCall call) throws Exception {
        return invoke(session, args);
    }

    // files

    // names or paths of the files that the call locks
    protected List<String> getFilesToLock(McpSession session, JsonNode args) {
        String file = McpAssemblers.getString(args, "file");
        return file != null ? List.of(file) : List.of();
    }

    // whether the tool modifies the files it locks, otherwise it only reads them
    protected boolean modifiesFiles() {
        return false;
    }
}
