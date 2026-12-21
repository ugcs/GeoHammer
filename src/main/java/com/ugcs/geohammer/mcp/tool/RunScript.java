package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpCall;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

import java.util.List;
import java.util.Map;

public class RunScript extends McpTool {

    private final Api api;

    public RunScript(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "run_script";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Run a processing script on an open file and wait for completion. ONLY use when the user "
                + "explicitly asked for a script to be run, either naming the script or asking to choose an "
                + "appropriate one. Never replace the regular data tools with a script on your own initiative. The "
                + "file is saved to a temporary copy in its own format (CSV for CSV files, SEG-Y for GPR files, "
                + "SVLOG for sonar logs), the script runs on it with the given parameters and the modified copy is "
                + "loaded back (undoable, the file on disk is not changed). Returns file_summary, the summary of "
                + "the file after the run as in {{get_file_summary}}, and script_result: succeeded, output (the "
                + "captured output of the script (stdout), the tail of a long one; left out when the script "
                + "printed nothing) and error (the reason of the failure, when succeeded is false). A script that "
                + "fails does not fail the call. Fails when the script does not apply to the template of the "
                + "file, a required parameter is not set or a value does not fit its type. May take minutes on "
                + "large files; missing Python dependencies are installed automatically on first use.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addFileProperty(schema);
        McpAssemblers.addProperty(schema, "script", "string",
                "Script file name from {{list_scripts}}, with or without the .py extension.");
        ObjectNode scriptParams = McpAssemblers.addProperty(schema, "script_parameters", "object",
                "Script parameters as name-value pairs; see the script's parameter list "
                + "in {{list_scripts}} for names, types and which are required. Values by type: "
                + "STRING any text; INTEGER a whole number, DOUBLE a number, both within min/max when "
                + "given; BOOLEAN true or false; ENUM exactly one of the listed enum_values; "
                + "COLUMN_NAME a series name of the file from {{list_series}}; LINE_INDEX a line "
                + "index of the file from {{list_lines}}; FILE_PATH an absolute path of an existing "
                + "file on this machine, FOLDER_PATH an absolute path of an existing folder.");
        scriptParams.putObject("additionalProperties");
        McpAssemblers.addRequired(schema, "script");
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
        Api.ScriptApi script = api.getScript(McpAssemblers.requireString(args, "script"));
        Map<String, String> scriptParameters = Nulls.toEmpty(McpAssemblers.getStringMap(args, "script_parameters"));

        ScriptResult scriptResult = script.run(scriptParameters, List.of(file.getPath()));
        ObjectNode result = McpAssemblers.newNode();
        result.set("file_summary", McpAssemblers.fileSummary(file.getSummary()));
        result.set("script_result", McpAssemblers.scriptResult(scriptResult));
        return McpAssemblers.text(result);
    }

    // a cancelled call interrupts the thread that waits for the script, which cancels the run
    @Override
    public ObjectNode invoke(McpSession session, JsonNode args, McpCall call) throws Exception {
        call.onCancel(Thread.currentThread()::interrupt);
        return invoke(session, args);
    }
}
