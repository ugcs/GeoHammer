package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.FilterType;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

import java.util.List;

public class FilterSeries extends McpTool {

    private final Api api;

    public FilterSeries(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "filter_series";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Run a filter on a data series of an open data file. The result is written into a new series "
                + "named after the source with a filter suffix: _LPF (lowpass), _LAG (timelag), _RM "
                + "(running_median). The source series is not changed. Filters: lowpass (filter_parameter = filter "
                + "length in measurements), timelag (filter_parameter = shift in measurements, may be negative), "
                + "running_median (filter_parameter = window size in measurements). The timelag shift is applied "
                + "as result[i] = source[i + filter_parameter]: a positive filter_parameter moves the series "
                + "earlier in time (towards the file start), a negative filter_parameter moves it later. Returns "
                + "the summary of the new series, the same as {{get_series_summary}}. NOT UNDOABLE: this tool only "
                + "adds a series, so the {{undo}} tool does not reverse it and would instead undo the last data "
                + "modification made before it. To reverse a filter, delete the series it created with "
                + "{{remove_series}}. Fails for a file whose type in {{list_files}} is \"gpr\".");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "series", "string", "Source series (column) name.");
        McpAssemblers.addEnumProperty(schema, "filter", List.of("lowpass", "timelag", "running_median"),
                "Filter to run: lowpass, timelag or running_median.");
        McpAssemblers.addProperty(schema, "filter_parameter", "integer", "Filter parameter, see the filter list.");
        McpAssemblers.addRequired(schema, "series", "filter", "filter_parameter");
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
        Api.SeriesApi series = file.getSeries(McpAssemblers.requireString(args, "series"));

        String filter = McpAssemblers.requireString(args, "filter");
        FilterType filterType = McpAssemblers.toFilterType(filter);
        int filterParameter = McpAssemblers.requireInt(args, "filter_parameter");

        Api.SeriesApi filtered = series.filter(filterType, filterParameter);
        return McpAssemblers.text(McpAssemblers.seriesSummary(filtered.getSummary()));
    }
}
