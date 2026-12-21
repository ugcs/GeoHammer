package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Strings;

public class OpenFile extends McpTool {

    private final Api api;

    public OpenFile(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "open_file";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Open a data file in GeoHammer, same as opening it from the app menu. Supported formats: CSV, "
                + "SGY, DZT, SVLOG, NMEA. The file is parsed, added to the open files ({{list_files}}) and becomes "
                + "the active file. A file that is already open is left as it is and is not read again. Returns "
                + "already_open, file_summary (the same as the entry of the file in {{list_files}}) and warnings, "
                + "the parser warnings if any. Fails with the parser error when the file cannot be opened. A file "
                + "that takes too long to open also fails, but its opening goes on: check {{list_files}} later. "
                + "Opening never shows dialogs in the app; a CSV file without a matching template fails, the user "
                + "has to open it manually in the app to create the template.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(schema, "path", "string",
                "Absolute path of the file on the machine running GeoHammer.");
        McpAssemblers.addRequired(schema, "path");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        String path = McpAssemblers.requireString(args, "path");

        boolean alreadyOpen = api.isFileOpen(path);
        Api.FileApi file = alreadyOpen
                ? api.getFile(path)
                : api.openFile(path);
        String warnings = alreadyOpen
                ? null
                : file.getParserWarnings();

        ObjectNode result = McpAssemblers.newNode();
        result.put("already_open", alreadyOpen);
        result.set("file_summary", McpAssemblers.fileSummary(file.getSummary()));
        if (!Strings.isNullOrEmpty(warnings)) {
            result.put("warnings", warnings);
        }
        return McpAssemblers.text(result);
    }
}
