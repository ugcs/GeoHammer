package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ExportCsv extends McpTool {

    private final Api api;

    public ExportCsv(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "export_csv";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Write the current data of an open data file to a temporary CSV file "
                + "and return its export_path and size (num_bytes), for full-resolution analysis with local tools. "
                + "Prefer this over paging {{get_series_values}} when a task needs every value: "
                + "{{get_decimated_series_values}} is capped at " + GetDecimatedSeriesValues.MAX_BUCKETS
                + " buckets per series and is only meant for overviews. "
                + "The export contains all values, one row per value in file order, and by default all series "
                + "exactly as {{list_series}} reports them, including series created in this session by "
                + "{{create_series}} and {{filter_series}}, and reflects every modification made so far "
                + "(cuts, edits, filters). Pass 'series' to export selected series only. "
                + "Do NOT read the file's original path from disk instead: that copy is the unmodified "
                + "file as opened and does not contain any in-session changes. "
                + "The temporary file is not cleaned up automatically. Write results back with {{import_csv}}: "
                + "process the export locally, keep every row in place and add or update columns, then import "
                + "the result. Passing the values through {{set_series_values}} or {{create_series}} instead "
                + "consumes context very quickly on large files."
                + " Fails for a file whose type in {{list_files}} is \"gpr\"; "
                + "read GPR traces with {{get_decimated_gpr_samples}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addArrayProperty(schema, "series", "string",
                "Optional names of the series to export, in this order. Default: all series.");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        List<String> seriesNames = McpAssemblers.getStrings(args, "series");
        String exportPath = file.exportCsv(seriesNames);

        ObjectNode result = McpAssemblers.newNode();
        result.put("export_path", exportPath);
        result.put("num_bytes", Files.size(Path.of(exportPath)));
        return McpAssemblers.text(result);
    }
}
