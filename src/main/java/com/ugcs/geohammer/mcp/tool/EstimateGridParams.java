package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class EstimateGridParams extends McpTool {

    private final Api api;

    public EstimateGridParams(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "estimate_grid_params";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Estimate gridding parameters of an open data file from the spacing of its survey lines. The "
                + "lines are detected from the track geometry; the line structure of the file is not used. Returns "
                + "line_spacing as estimated, without rounding, and grid_params: cell_size (a fifth of the line "
                + "spacing) and blanking_distance (the line spacing), both rounded to 2 decimal places and kept "
                + "within 0.01 to 100; all in meters. Pass cell_size and blanking_distance to {{build_grid}}. Does "
                + "not run gridding and does not change the file, its grid or saved parameters. Fails when the "
                + "track has no parallel survey lines.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));

        Double lineSpacing = file.estimateLineSpacing();
        GridParams gridParams = file.estimateGridParams(lineSpacing);
        if (lineSpacing == null || gridParams == null) {
            throw new IllegalArgumentException("No survey lines detected: "
                    + "the track of the file has no parallel lines");
        }

        ObjectNode result = McpAssemblers.newNode();
        result.put("line_spacing", lineSpacing);
        result.set("grid_params", McpAssemblers.gridParams(gridParams));
        return McpAssemblers.text(result);
    }
}
