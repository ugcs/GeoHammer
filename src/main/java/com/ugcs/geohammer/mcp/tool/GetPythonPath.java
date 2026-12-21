package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetPythonPath extends McpTool {

    private final Api api;

    public GetPythonPath(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_python_path";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Path of the Python interpreter that runs the scripts: the path set in the application "
                + "preferences, or the Python found on the system path when none is set. Returns python_path. "
                + "Fails when no interpreter is set or found; set one with {{set_python_path}}.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ObjectNode result = McpAssemblers.newNode();
        result.put("python_path", api.getPythonPath());
        return McpAssemblers.text(result);
    }
}
