package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class ImportCsv extends McpTool {

    private final Api api;

    public ImportCsv(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "import_csv";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Load series values from a CSV file on disk into an open data file. This is the way to write "
                + "bulk results back after {{export_csv}}: process the export locally, save it as CSV and import "
                + "it here instead of passing values through {{set_series_values}} or {{create_series}}. The CSV "
                + "must have a header row and exactly one row per value of the open file, in file order: row N is "
                + "written to value index N, there is no row matching by index or coordinates, and the import is "
                + "rejected if the row count differs from num_values of the file. Do not drop, reorder or append "
                + "rows. Columns are matched to series by header: an existing series is overwritten, a read-only "
                + "one included, an unknown header creates a new series. By default every column is imported; pass "
                + "'series' to import selected columns only. Cells may be numbers or text, an empty cell is a null. "
                + "If the mark series is imported, marks are recreated from it (non-zero means marked). A failed "
                + "import leaves the file unchanged. The change is shown in the app immediately, supports undo and "
                + "marks the file as unsaved. Returns the summary of the file after the change, the same as "
                + "{{get_file_summary}}; see the resulting series with {{list_series}}. Fails for a file whose "
                + "type in {{list_files}} is \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "import_path", "string", "Full path of the CSV file to import.");
        McpAssemblers.addArrayProperty(schema, "series", "string",
                "Optional headers of the columns to import. Default: all columns.");
        McpAssemblers.addRequired(schema, "import_path");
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
        String importPath = McpAssemblers.requireString(args, "import_path");
        List<String> seriesNames = McpAssemblers.getStrings(args, "series");
        file.importCsv(importPath, seriesNames);
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
