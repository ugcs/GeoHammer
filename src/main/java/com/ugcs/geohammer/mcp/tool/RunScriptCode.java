package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class RunScriptCode extends McpTool {

    private final Api api;

    public RunScriptCode(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "run_script_code";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Run Python code inside GeoHammer and wait for completion. The code is not stored as a script. It "
                + "reads and changes the open files through script_context.api(): read {{get_api_reference}} "
                + "before writing it. No parameters are passed to the code: it finds the files itself with "
                + "script_context.api().listFiles() or getFile(name). Fails when no file is open. Changes are "
                + "shown in the app immediately. Each changing call of the code is a separate undo step for the "
                + "user in the app; {{undo}} does not undo them. After the code changed a file, read the file "
                + "again, for example with {{get_file_summary}}, before changing it with other tools: a change of "
                + "a file that was not read again is rejected. Returns succeeded, output (what the code printed, "
                + "the tail of a long one; left out when it printed nothing) and error (the reason of the "
                + "failure, when succeeded is false). Code that fails does not fail the call, and the changes it "
                + "made before the failure are kept. May take minutes on large files and cannot be stopped once "
                + "started; Python packages that the code imports are installed automatically on first use.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(schema, "code", "string", "Python source code to run.");
        McpAssemblers.addRequired(schema, "code");
        tool.set("inputSchema", schema);
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ScriptResult scriptResult = api.runScriptCode(McpAssemblers.requireString(args, "code"));
        return McpAssemblers.text(McpAssemblers.scriptResult(scriptResult));
    }
}
