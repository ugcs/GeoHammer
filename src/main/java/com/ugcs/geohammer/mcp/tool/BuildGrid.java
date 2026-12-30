package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class BuildGrid extends McpTool {

    private final Api api;

    public BuildGrid(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "build_grid";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Build a grid (spatial interpolation) of a data series of an open data file and show it as a map "
                + "overlay. Replaces the current grid of the file. May take a while on large files. A grid above "
                + "the internal size limit (currently 50 million cells, may change) is rejected with an error; use "
                + "a larger cell size. Get suitable parameters from {{estimate_grid_params}}. The display options "
                + "of the grid (the color scale, analytic signal, smoothing and hill-shading) are optional: an "
                + "omitted one takes its default value for the series, and the color scale spans the series values "
                + "unless a range was saved for the series; change them later with {{set_grid_filter}}. Returns "
                + "grid_summary (series_name, grid_params, the width and height of the grid in cells and bounds, "
                + "the extent of the grid as [south, west, north, east] in degrees) and "
                + "grid_filter, the display options applied. Makes no sense for a file whose type in {{list_files}} is "
                + "\"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Series (column) name.");
        McpAssemblers.addProperty(schema, "cell_size", "number", "Grid cell size in meters.");
        McpAssemblers.addProperty(schema, "blanking_distance", "number",
                "Blanking distance in meters: gaps between data points up to twice this wide are filled. "
                + "Wider gaps and the area outside the survey are left empty beyond one cell from the data.");
        McpAssemblers.addGridFilterProperties(schema, api.listPalettes(), api.listSpectrums());
        McpAssemblers.addRequired(schema, "series", "cell_size", "blanking_distance");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));
        double cellSize = McpAssemblers.requireDouble(args, "cell_size");
        double blankingDistance = McpAssemblers.requireDouble(args, "blanking_distance");
        GridParams gridParams = new GridParams(cellSize, blankingDistance);
        GridFilter gridFilter = McpAssemblers.toGridFilter(args, series.getDefaultGridFilter());
        // set before the grid is built, so that the grid is shown with the filter at once
        series.setGridFilter(gridFilter);
        GridSummary gridSummary = series.buildGrid(gridParams);
        ObjectNode result = McpAssemblers.newNode();
        result.set("grid_summary", McpAssemblers.gridSummary(gridSummary));
        result.set("grid_filter", McpAssemblers.gridFilter(gridFilter));
        return McpAssemblers.text(result);
    }
}
