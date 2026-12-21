package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetScriptCode extends McpTool {

    private final Api api;

    public GetScriptCode(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_script_code";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Read a script: returns it as {{list_scripts}} lists it, with its Python source code in code. "
                + "Only for a script the user asked to run or inspect.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(schema, "script", "string",
                "Script file name from {{list_scripts}}, with or without the .py extension.");
        McpAssemblers.addRequired(schema, "script");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.ScriptApi script = api.getScript(McpAssemblers.requireString(args, "script"));

        ObjectNode result = McpAssemblers.scriptSchema(script.getSchema());
        result.put("code", script.getCode());
        return McpAssemblers.text(result);
    }
}
