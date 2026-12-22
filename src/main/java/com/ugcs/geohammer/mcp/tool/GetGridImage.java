package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GeoBounds;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class GetGridImage extends McpTool {

    private static final int DEFAULT_WIDTH = 800;

    private final Api api;

    public GetGridImage(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "get_grid_image";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Render the current grid of an open data file to a PNG image "
                + "covering the full grid extent. Requires {{build_grid}} first; fails while the built "
                + "grid is not ready to be drawn yet, repeat the call then. Returns the image and "
                + "grid_summary, the summary of the rendered grid as in {{build_grid}}.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "width", "integer",
                "Image width in pixels, default " + DEFAULT_WIDTH + ", maximum 2000.");
        McpAssemblers.addArrayProperty(schema, "bounds", "number",
                "Geographic region to render as [south, west, north, east] in degrees "
                + "(minimum latitude, minimum longitude, maximum latitude, maximum longitude); "
                + "zooms the image to that part of the grid. Default: the full grid extent.");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        GridSummary grid = file.getGridSummary();
        if (grid == null) {
            throw new IllegalArgumentException("File has no grid, build it with {{build_grid}}");
        }

        int width = McpAssemblers.getInt(args, "width", DEFAULT_WIDTH);
        GeoBounds geoBounds = McpAssemblers.toGeoBounds(args.get("bounds"));
        byte[] image = geoBounds != null
                ? file.getGridImage(width, geoBounds)
                : file.getGridImage(width);

        ObjectNode result = McpAssemblers.newNode();
        result.set("grid_summary", McpAssemblers.gridSummary(grid));
        return McpAssemblers.textWithImage(result, image);
    }
}
