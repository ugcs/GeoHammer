package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class ListFiles extends McpTool {

    private final Api api;

    public ListFiles(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "list_files";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "List files opened in GeoHammer. Returns for each file: name, path, type, template_name (the "
                + "format template the file was parsed with), num_values (number of values, for GPR files: "
                + "traces), num_lines (survey lines), num_series (0 for GPR files), version (changes with every "
                + "modification of the file), unsaved, locked and selected (the active file of the app, see "
                + "{{select_file}}). A locked file is in use by a call of another client: calls on it wait for "
                + "the file and fail if it stays locked. The type is \"csv\", \"sonar\" (SVLOG) or \"nmea\" for "
                + "data files, which hold a sequence of values, one per measurement, and \"gpr\" for ground "
                + "penetrating radar files (SGY, DZT), which hold a sequence of traces. Series and filter tools "
                + "work on data files; GPR tools work on \"gpr\" files; marks, line and crop tools work on both.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ArrayNode result = McpAssemblers.newArrayNode();
        for (Api.FileApi file : api.listFiles()) {
            result.add(McpAssemblers.fileSummary(file.getSummary()));
        }
        return McpAssemblers.text(result);
    }
}
