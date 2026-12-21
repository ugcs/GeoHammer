package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.mcp.McpCall;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.service.script.ScriptRunner;
import com.ugcs.geohammer.service.script.loader.ScriptMetadataLoader;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.util.Templates;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class RunScript extends ScriptTool {

    // a client aborts a call that stays silent for a few minutes
    private static final int PROGRESS_INTERVAL_SECONDS = 10;

    private static final int MAX_SCRIPT_OUTPUT_CHARS = 20000;

    private final ScriptRunner scriptRunner;

    public RunScript(Model model, ScriptMetadataLoader scriptMetadataLoader,
                     ScriptPaths scriptPaths, ScriptRunner scriptRunner) {
        super(model, scriptMetadataLoader, scriptPaths);
        this.scriptRunner = scriptRunner;
    }

    @Override
    public String getName() {
        return "run_script";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = descriptor("Run a processing script on an open file and wait for completion. "
                + "ONLY use when the user explicitly asked for a script to be run, either naming the "
                + "script or asking to choose an appropriate one. Never replace the regular data tools "
                + "with a script on your own initiative. "
                + "The file is saved to a temporary copy in its own format (CSV for CSV files, SEG-Y "
                + "for GPR files, SVLOG for sonar logs), the script runs on it with the given "
                + "parameters, the modified copy is loaded back (undoable, the file on disk is not "
                + "changed) and the captured script output (stdout) is returned. "
                + "May take minutes on large files; missing Python dependencies are installed "
                + "automatically on first use.");
        ObjectNode schema = objectSchema();
        addProperty(schema, "script", "string",
                "Script file name from {{list_scripts}}, with or without the .py extension.");
        addFileProperty(schema);
        ObjectNode scriptParams = addProperty(schema, "params", "object",
                "Script parameters as name-value pairs; see the script's parameter list "
                + "in {{list_scripts}} for names, types and which are required. Values by type: "
                + "STRING any text; INTEGER a whole number, DOUBLE a number, both within min/max when "
                + "given; BOOLEAN true or false; ENUM exactly one of the listed enumValues; "
                + "COLUMN_NAME a series name of the file from {{list_series}}; LINE_INDEX a line "
                + "number of the file from {{list_lines}}; FILE_PATH an absolute path of an existing "
                + "file on this machine, FOLDER_PATH an absolute path of an existing folder.");
        scriptParams.putObject("additionalProperties");
        schema.withArrayProperty("required").add("script");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    protected boolean modifiesFiles() {
        return true;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        return invoke(session, args, new McpCall(null));
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args, McpCall call) throws Exception {
        String scriptName = requiredString(args, "script");
        String fileName = optionalString(args, "file");
        ScriptMetadata metadata = findScript(scriptName);

        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = args.get("params");
        if (paramsNode != null && paramsNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = paramsNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                JsonNode value = field.getValue();
                params.put(field.getKey(), value.isTextual() ? value.asText() : value.toString());
            }
        }
        for (ScriptParameter parameter : metadata.parameters()) {
            if (!parameter.isVisible() && params.containsKey(parameter.name())) {
                throw new IllegalArgumentException("Parameter '" + parameter.name()
                        + "' is set by GeoHammer and cannot be passed");
            }
        }
        SgyFile dataFile = resolveFile(fileName);
        if (!metadata.appliesTo(dataFile)) {
            throw new IllegalArgumentException("Script does not apply to this file: it supports templates "
                    + metadata.templates() + ", the file's template is " + Templates.getTemplateName(dataFile));
        }

        try {
            metadata.validateParameters(params);
        } catch (ScriptValidationException e) {
            throw new IllegalArgumentException(e.getMessage());
        }

        CompletableFuture<String> future = scriptRunner.submit(List.of(dataFile), metadata, params);
        call.onCancel(() -> future.cancel(true));

        long startTime = System.nanoTime();
        String output = null;
        try {
            while (output == null) {
                try {
                    output = future.get(PROGRESS_INTERVAL_SECONDS, TimeUnit.SECONDS);
                } catch (TimeoutException e) {
                    Duration elapsed = Duration.ofNanos(System.nanoTime() - startTime);
                    call.reportProgress(elapsed.toSeconds(), progressMessage(elapsed));
                }
            }
        } catch (InterruptedException e) {
            future.cancel(true);
            throw e;
        } catch (CancellationException e) {
            throw new IllegalStateException("Script run was cancelled");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ScriptExecutionException scriptError) {
                throw new IllegalStateException("Script failed: " + scriptError.getMessage()
                        + outputTail(scriptError.getOutput()));
            }
            throw e;
        }
        return text("Script completed" + outputTail(output));
    }

    private static String progressMessage(Duration elapsed) {
        return "Running for " + elapsed.toMinutes() + " min " + elapsed.toSecondsPart() + " s";
    }

    private static String outputTail(String output) {
        String text = output.strip();
        if (text.isEmpty()) {
            return "";
        }
        if (text.length() > MAX_SCRIPT_OUTPUT_CHARS) {
            text = "..." + text.substring(text.length() - MAX_SCRIPT_OUTPUT_CHARS);
        }
        return "\n\nScript output:\n" + text;
    }
}
