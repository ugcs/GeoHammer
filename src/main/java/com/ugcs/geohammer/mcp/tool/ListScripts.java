package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;

public class ListScripts extends McpTool {

    private final Api api;

    public ListScripts(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "list_scripts";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "List processing scripts available in GeoHammer. ONLY call this when the user explicitly "
                + "mentions scripts, for example asks to run a script, to pick a suitable script, or to see which "
                + "scripts exist. Do NOT call it to look for a shortcut for an ordinary request: normal tasks are "
                + "done with the other tools, not with scripts. Scripts are Python programs stored in the "
                + "GeoHammer scripts folder; a script works on an open file, may modify it (with undo) and may "
                + "print results. Returns for each script: file_name, display_name, templates (the file "
                + "templates it "
                + "applies to, matched against template_name of the file in {{list_files}}; \"csv\" means any CSV "
                + "file), operating_systems (\"win\", \"mac\", \"linux\"; set only for a script that does not run "
                + "on every system), embedded (true for a script that runs inside GeoHammer through its API, as "
                + "{{create_script}} writes them), description when set, and parameters; a parameter has name, display_name, type, "
                + "required, visible "
                + "(true for every listed parameter: a hidden one gets its value from GeoHammer and is not "
                + "listed) and, when set, description, default_value, enum_values, min, max and semantic.");
        tool.set("inputSchema", McpAssemblers.objectSchema());
        return tool;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ArrayNode result = McpAssemblers.newArrayNode();
        for (Api.ScriptApi script : api.listScripts()) {
            result.add(McpAssemblers.scriptSchema(script.getSchema()));
        }
        return McpAssemblers.text(result);
    }
}
