package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetScreenshot extends McpTool {

    private final Api api;

    public GetScreenshot(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_screenshot";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(), "Screenshot of the whole GeoHammer window: "
                + "map, charts and tool panels as the user sees them.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        return McpAssemblers.textWithImage(TextNode.valueOf("GeoHammer window"), api.getScreenshot());
    }
}
