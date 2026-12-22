package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetApiReference extends McpTool {

    private final Api api;

    public GetApiReference(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_api_reference";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Reference of the API that Python code calls inside GeoHammer through script_context.api(): the "
                + "operations on open files, series, lines, marks, grids and GPR samples, the types they take "
                + "and return, the rules for arrays and an example. Read it before writing code for "
                + "{{run_script_code}}. Returns api_reference, the reference in Markdown.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ObjectNode result = McpAssemblers.newNode();
        result.put("api_reference", api.getApiReference());
        return McpAssemblers.text(result);
    }
}
