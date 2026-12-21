package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.GeoPoint;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;

public class CropToPolygon extends McpTool {

    private final Api api;

    public CropToPolygon(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "crop_to_polygon";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Crop an open file by a geographic region: keeps only the values located inside the polygon "
                + "and removes the rest. Line numbering is updated to keep lines continuous. Supports undo. "
                + "Returns the summary of the file after the change, the same as {{get_file_summary}}, with the "
                + "resulting num_values.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        ObjectNode polygon = McpAssemblers.addProperty(schema, "polygon", "array",
                "Polygon vertices as [latitude, longitude] pairs, at least 3.");
        ObjectNode vertex = polygon.putObject("items");
        vertex.put("type", "array");
        vertex.putObject("items").put("type", "number");
        McpAssemblers.addRequired(schema, "polygon");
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
        List<GeoPoint> polygon = McpAssemblers.getGeoPoints(args, "polygon");
        if (Nulls.isNullOrEmpty(polygon)) {
            throw new IllegalArgumentException("polygon must be a non-empty array of [latitude, longitude] pairs");
        }
        file.cropToPolygon(polygon);
        return McpAssemblers.text(McpAssemblers.fileSummary(file.getSummary()));
    }
}
