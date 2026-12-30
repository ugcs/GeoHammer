package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class Undo extends McpTool {

    private final Api api;

    public Undo(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "undo";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(), "Undo the last data modification made by this client. "
                + "Returns the summaries of the restored files, the same as their entries in {{list_files}}. "
                + "A client can undo only its own modifications, newest first: call it again to undo "
                + "earlier ones. The undo is rejected and nothing is changed if the last modification "
                + "in the GeoHammer undo history was made by another client or in the app, on any file. "
                + "The history keeps only recent modifications and is lost when the client reconnects "
                + "or GeoHammer restarts. "
                + "Undoable tools: {{set_series_values}}, {{create_series}}, {{remove_series}}, {{import_csv}}, "
                + "{{crop_to_ranges}}, {{split_line}}, "
                + "{{merge_line_with_next}}, {{remove_line}}, {{crop_to_polygon}}, {{crop_gpr_samples}}, "
                + "{{remove_gpr_background}}, {{run_script}} (scripts that modify the file). "
                + "{{filter_series}}, {{add_marks}}, {{remove_marks}}, {{build_grid}} and {{set_grid_filter}} "
                + "do NOT push an "
                + "undo frame, so calling {{undo}} after a filter reverts this client's modification made "
                + "before the filter (for example a preceding cut) and leaves the filtered series in place. "
                + "Reverse a filter with {{remove_series}} instead.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    protected boolean modifiesFiles() {
        return true;
    }

    // files of the last modification if the session made it
    @Override
    protected List<String> getFilesToLock(McpSession session, JsonNode args) {
        return api.listUndoFiles(session.getId());
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        List<String> paths = api.undo(session.getId());
        if (paths.isEmpty()) {
            throw new IllegalArgumentException("Nothing undone: the GeoHammer undo history is empty "
                    + "or its last modification was not made by this client");
        }
        ArrayNode result = McpAssemblers.newArrayNode();
        for (String path : paths) {
            result.add(McpAssemblers.fileSummary(api.getFile(path).getSummary()));
        }
        return McpAssemblers.text(result);
    }
}
