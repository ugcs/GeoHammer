package com.ugcs.geohammer.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.tool.FilterSeries;
import com.ugcs.geohammer.mcp.tool.GetApiReference;
import com.ugcs.geohammer.mcp.tool.RemoveMarks;
import com.ugcs.geohammer.mcp.tool.CreateScript;
import com.ugcs.geohammer.mcp.tool.CreateSeries;
import com.ugcs.geohammer.mcp.tool.CropToPolygon;
import com.ugcs.geohammer.mcp.tool.CropGprSamples;
import com.ugcs.geohammer.mcp.tool.CropToRanges;
import com.ugcs.geohammer.mcp.tool.RemoveLine;
import com.ugcs.geohammer.mcp.tool.EstimateGridParams;
import com.ugcs.geohammer.mcp.tool.ExportCsv;
import com.ugcs.geohammer.mcp.tool.GetChartImage;
import com.ugcs.geohammer.mcp.tool.GetFileSummary;
import com.ugcs.geohammer.mcp.tool.GetFileSampling;
import com.ugcs.geohammer.mcp.tool.GetGprSummary;
import com.ugcs.geohammer.mcp.tool.GetGridImage;
import com.ugcs.geohammer.mcp.tool.GetScreenshot;
import com.ugcs.geohammer.mcp.tool.GetScriptCode;
import com.ugcs.geohammer.mcp.tool.GetSeriesSummary;
import com.ugcs.geohammer.mcp.tool.GetSeriesStats;
import com.ugcs.geohammer.mcp.tool.ImportCsv;
import com.ugcs.geohammer.mcp.tool.ListFiles;
import com.ugcs.geohammer.mcp.tool.ListLines;
import com.ugcs.geohammer.mcp.tool.ListScripts;
import com.ugcs.geohammer.mcp.tool.ListSeries;
import com.ugcs.geohammer.mcp.tool.MergeLineWithNext;
import com.ugcs.geohammer.mcp.tool.OpenFile;
import com.ugcs.geohammer.mcp.tool.AddMarks;
import com.ugcs.geohammer.mcp.tool.GetDecimatedGprSamples;
import com.ugcs.geohammer.mcp.tool.GetDecimatedSeriesValues;
import com.ugcs.geohammer.mcp.tool.GetSeriesValues;
import com.ugcs.geohammer.mcp.tool.RemoveGprBackground;
import com.ugcs.geohammer.mcp.tool.RemoveSeries;
import com.ugcs.geohammer.mcp.tool.BuildGrid;
import com.ugcs.geohammer.mcp.tool.RunScript;
import com.ugcs.geohammer.mcp.tool.RunScriptCode;
import com.ugcs.geohammer.mcp.tool.SelectFile;
import com.ugcs.geohammer.mcp.tool.SelectSeries;
import com.ugcs.geohammer.mcp.tool.SetGridFilter;
import com.ugcs.geohammer.mcp.tool.SplitLine;
import com.ugcs.geohammer.mcp.tool.Undo;
import com.ugcs.geohammer.mcp.tool.SetSeriesValues;
import com.ugcs.geohammer.util.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Registry of MCP tools: owns the tool inventory, serves tools/list and dispatches tools/call.
@Component
public class McpTools {

    private static final Logger log = LoggerFactory.getLogger(McpTools.class);

    // {{tool_name}} in a tool description, resolved against the registry
    private static final Pattern TOOL_REFERENCE = Pattern.compile("\\{\\{([a-z0-9_]+)}}");

    private static final Pattern TOOL_NAME = Pattern.compile("[a-zA-Z0-9_-]{1,64}");

    private final Api api;

    private final Map<String, McpTool> tools = new LinkedHashMap<>();

    public McpTools(Api api) {
        this.api = api;

        register(new ListFiles(api));
        register(new OpenFile(api));
        register(new ListSeries(api));
        register(new GetSeriesValues(api));
        register(new SetSeriesValues(api));
        register(new AddMarks(api));
        register(new RemoveMarks(api));
        register(new SelectFile(api));
        register(new RemoveSeries(api));
        register(new SelectSeries(api));
        register(new CreateSeries(api));
        register(new FilterSeries(api));
        register(new BuildGrid(api));
        register(new SetGridFilter(api));
        register(new EstimateGridParams(api));
        register(new ListLines(api));
        register(new SplitLine(api));
        register(new MergeLineWithNext(api));
        register(new RemoveLine(api));
        register(new CropToPolygon(api));
        register(new GetDecimatedSeriesValues(api));
        register(new ExportCsv(api));
        register(new ImportCsv(api));
        register(new GetSeriesSummary(api));
        register(new GetSeriesStats(api));
        register(new GetFileSummary(api));
        register(new GetFileSampling(api));
        register(new GetGridImage(api));
        register(new GetChartImage(api));
        register(new GetScreenshot(api));
        register(new Undo(api));
        register(new CropToRanges(api));
        register(new GetGprSummary(api));
        register(new GetDecimatedGprSamples(api));
        register(new RemoveGprBackground(api));
        register(new CropGprSamples(api));
        register(new ListScripts(api));
        register(new GetScriptCode(api));
        register(new RunScript(api));
        register(new CreateScript(api));
        register(new RunScriptCode(api));
        register(new GetApiReference(api));
    }

    private void register(McpTool tool) {
        String name = tool.getName();
        if (!TOOL_NAME.matcher(name).matches()) {
            throw new IllegalStateException("Invalid MCP tool name: " + name);
        }
        McpTool previous = tools.put(name, tool);
        if (previous != null) {
            throw new IllegalStateException("Duplicate MCP tool name: " + name);
        }
    }

    public ArrayNode listTools() {
        ArrayNode list = McpAssemblers.newArrayNode();
        for (McpTool tool : tools.values()) {
            ObjectNode descriptor = tool.buildSchema();
            resolveReferences(tool.getName(), descriptor);
            checkRequiredProperties(tool.getName(), descriptor);
            list.add(descriptor);
        }
        return list;
    }

    // the files are locked with the session as the origin, so that the session can undo
    // the modifications it makes under the lock
    public ObjectNode callTool(McpSession session, JsonNode params, McpCall call) {
        String name = params.path("name").asText(Strings.empty());
        JsonNode args = params.path("arguments");
        McpTool tool = tools.get(name);
        if (tool == null) {
            return McpAssemblers.error("Unknown tool: " + name);
        }
        try {
            List<String> paths = tool.getFilesToLock(session, args);
            return api.withLock(paths, session.getId(), () -> invoke(tool, session, args, paths, call));
        } catch (Exception e) {
            // nobody waits for the result of a cancelled call
            if (!call.isCancelled()) {
                log.error("MCP tool call failed: " + name, e);
            }
            return McpAssemblers.error(resolveReferences(name, message(e)));
        }
    }

    // optimistic check of the locked files: a write is rejected if a file
    // was modified since the session last read it
    private ObjectNode invoke(McpTool tool, McpSession session, JsonNode args, List<String> paths, McpCall call)
            throws Exception {
        if (tool.modifiesFiles()) {
            for (String path : paths) {
                Api.FileApi file = api.getFile(path);
                session.checkWrite(file.getPath(), file.getSummary().version());
            }
        }

        ObjectNode result = tool.invoke(session, args, call);

        // modifications update file versions themselves: a modification assigns
        // a new version, undo restores the version of a snapshot
        for (String path : paths) {
            Api.FileApi file = api.getFile(path);
            session.trackRead(file.getPath(), file.getSummary().version());
        }
        return result;
    }

    private static String message(Exception e) {
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    // replaces {{tool_name}} placeholders with actual tool names; an unknown reference
    // is logged and left in place, so a stale link never breaks the server
    private void resolveReferences(String toolName, JsonNode node) {
        if (node instanceof ObjectNode object) {
            for (Map.Entry<String, JsonNode> property : object.properties()) {
                JsonNode value = property.getValue();
                if (value.isTextual()) {
                    property.setValue(TextNode.valueOf(resolveReferences(toolName, value.asText())));
                } else {
                    resolveReferences(toolName, value);
                }
            }
        } else if (node instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                JsonNode item = array.get(i);
                if (item.isTextual()) {
                    array.set(i, TextNode.valueOf(resolveReferences(toolName, item.asText())));
                } else {
                    resolveReferences(toolName, item);
                }
            }
        }
    }

    private String resolveReferences(String toolName, String text) {
        Matcher matcher = TOOL_REFERENCE.matcher(text);
        StringBuilder resolved = new StringBuilder();
        while (matcher.find()) {
            String reference = matcher.group(1);
            boolean known = tools.containsKey(reference);
            if (!known) {
                log.error("MCP tool {} references unknown tool: {}", toolName, reference);
            }
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(known ? reference : matcher.group()));
        }
        matcher.appendTail(resolved);
        return resolved.toString();
    }

    // a required argument that is not declared as a property is never validated
    private void checkRequiredProperties(String toolName, ObjectNode descriptor) {
        JsonNode schema = descriptor.path("inputSchema");
        JsonNode properties = schema.path("properties");
        for (JsonNode required : schema.path("required")) {
            if (!properties.has(required.asText())) {
                log.error("MCP tool {} requires an undeclared argument: {}", toolName, required.asText());
            }
        }
    }
}
