package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class SetGridFilter extends McpTool {

    private final Api api;

    public SetGridFilter(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "set_grid_filter";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Change the display options of the grid of a data series: the color scale, analytic signal, "
                + "smoothing and hill-shading. The options match the gridding tool in the UI and do not rebuild "
                + "the grid. Omitted options keep their current values. Returns the resulting options. Fails when "
                + "the file has no grid of the series: build it with {{build_grid}} first.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Name of the series the grid is built from.");
        McpAssemblers.addGridFilterProperties(schema, api.listPalettes(), api.listSpectrums());
        McpAssemblers.addRequired(schema, "series");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        Api.FileApi file = api.getFile(McpAssemblers.requireString(args, "file"));
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));
        GridSummary grid = file.getGridSummary();
        if (grid == null || !grid.seriesName().equals(series.getName())) {
            throw new IllegalArgumentException("File has no grid of series " + series.getName()
                    + ", build it with {{build_grid}}");
        }
        GridFilter gridFilter = McpAssemblers.toGridFilter(args, series.getGridFilter());
        series.setGridFilter(gridFilter);
        return McpAssemblers.text(McpAssemblers.gridFilter(gridFilter));
    }
}
