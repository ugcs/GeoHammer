package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class RemoveGprBackground extends McpTool {

    private final Api api;

    public RemoveGprBackground(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "remove_gpr_background";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Remove background noise from an open GPR file by subtracting the average horizontal profile "
                + "from all traces. Same as the 'Remove background' button in the UI. Does nothing when the "
                + "background is already removed. Supports undo. Returns the summary of the file after the change, "
                + "the same as {{get_gpr_summary}}. Fails for a file whose type in {{list_files}} is not \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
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
        file.removeGprBackground();
        return McpAssemblers.text(McpAssemblers.gprSummary(file.getGprSummary()));
    }
}
