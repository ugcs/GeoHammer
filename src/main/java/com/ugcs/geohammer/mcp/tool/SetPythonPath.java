package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class SetPythonPath extends McpTool {

    private final Api api;

    public SetPythonPath(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "set_python_path";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Set the Python interpreter that runs the scripts. The setting persists in the application "
                + "preferences. Returns python_path as set. Fails when there is no file at the path. The "
                + "interpreter itself is not checked here: scripts need Python 3.8 or newer, which is checked when "
                + "a script runs. See the current interpreter with {{get_python_path}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(schema, "path", "string", "Full path of the Python executable.");
        McpAssemblers.addRequired(schema, "path");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        api.setPythonPath(McpAssemblers.requireString(args, "path"));
        ObjectNode result = McpAssemblers.newNode();
        result.put("python_path", api.getPythonPath());
        return McpAssemblers.text(result);
    }
}
