package com.ugcs.geohammer.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.mcp.McpAssemblers;
import com.ugcs.geohammer.mcp.McpSession;
import com.ugcs.geohammer.mcp.McpTool;
import com.ugcs.geohammer.util.Nulls;

public class CreateScript extends McpTool {

    private final Api api;

    public CreateScript(Api api) {
        this.api = api;
    }

    @Override
    public String getName() {
        return "create_script";
    }

    @Override
    public ObjectNode buildSchema() {
        ObjectNode tool = McpAssemblers.descriptor(getName(),
                "Create (or overwrite) a reusable processing script in the "
                + "GeoHammer user scripts folder, making it available to {{run_script}} and to the Scripts tool "
                + "in the UI. Returns the created script as {{list_scripts}} lists it. "
                + "ONLY use when the user explicitly asks to store an algorithm as a GeoHammer script; "
                + "the usual case is that a result has already been achieved in the session and the "
                + "user then asks to save that work as a script. Scripts are a user-facing library, "
                + "not a scratchpad: never create one to hold intermediate results, temporary code, or "
                + "a step of a task the user did not ask to keep. If unsure whether the user wants a "
                + "script saved, ask instead of creating one. "
                + "\n\nScript contract. A script is <name>.py plus a generated <name>.json with the "
                + "metadata given here (no requirements file: the packages the code imports are installed on "
                + "the first run). The code runs inside GeoHammer, once for every file it is run on, and "
                + "works with the open file through script_context.api(): read {{get_api_reference}} before "
                + "writing it. script_context.params() holds the declared parameters by name and "
                + "\"source-path\", the path of the open file of the run: "
                + "file = script_context.api().getFile(script_context.params().get(\"source-path\")). "
                + "A parameter value is an int for INTEGER and LINE_INDEX, a float for DOUBLE, a bool for "
                + "BOOLEAN and a str for the rest; a parameter that has no value is not in params. "
                + "The script reads and changes the file only through the API and never writes to the "
                + "file on disk; every changing call is a separate undo frame in the app. "
                + "Templates name the position and line columns differently (e.g. lat/lon), so do not "
                + "hard-code Latitude, Longitude or Line: declare a COLUMN_NAME parameter with a "
                + "semantic, e.g. {\"name\": \"latitude-column\", \"type\": \"COLUMN_NAME\", \"semantic\": "
                + "\"Latitude\"}; it receives the name of that series in each processed file and is "
                + "hidden from the user unless visible is true. "
                + "To return results without changing data, print them: printed lines are shown to the "
                + "user. Raise an exception to report a failure.");
        ObjectNode schema = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(schema, "script", "string",
                "Script file name without extension; letters, digits, underscore and dash only.");
        McpAssemblers.addProperty(schema, "display_name", "string",
                "Human-readable name shown in the UI; defaults to the file name.");
        McpAssemblers.addProperty(schema, "description", "string", "What the script does.");
        McpAssemblers.addProperty(schema, "code", "string", "Python source code of the script.");
        ObjectNode createParams = McpAssemblers.addProperty(schema, "parameters", "array",
                "Declared script parameters in UI order; the script reads each one with "
                + "script_context.params().get(name). In the UI, COLUMN_NAME is a dropdown of the file's data columns, "
                + "ENUM a dropdown of enum_values, LINE_INDEX a survey line selector, FOLDER_PATH a "
                + "folder chooser that defaults to the data file's folder (use it for export "
                + "destinations), FILE_PATH a file chooser, STRING a plain text field, "
                + "BOOLEAN a checkbox. FILE_PATH and FOLDER_PATH values must point to an existing "
                + "file or folder, so do not use them for outputs the script creates itself.");
        createParams.set("items", parameterSchema());
        McpAssemblers.addArrayProperty(schema, "templates", "string",
                "File templates the script applies to; the script is offered in the UI only for files "
                + "whose template is listed. Use \"csv\" for any CSV file (the default when omitted or "
                + "empty), \"sgy\" for GPR/SEG-Y files, \"dzt\" for GSSI GPR files, \"SVLOG\" for "
                + "sonar logs, or specific CSV template names as reported by {{list_files}} "
                + "(for example \"MagNIMBUS\", \"MagDrone R3\") to restrict the script to those.");
        McpAssemblers.addProperty(schema, "overwrite", "boolean",
                "Set true to replace an existing script with the same name, default false.");
        McpAssemblers.addRequired(schema, "script", "code");
        tool.set("inputSchema", schema);
        return tool;
    }

    private ObjectNode parameterSchema() {
        ObjectNode item = McpAssemblers.objectSchema();
        McpAssemblers.addProperty(item, "name", "string",
                "Name the script reads the value by; letters, digits and dashes.");
        McpAssemblers.addProperty(item, "display_name", "string", "Label shown in the UI; defaults to name.");
        McpAssemblers.addProperty(item, "description", "string", "What the parameter means.");
        McpAssemblers.addEnumProperty(item, "type", api.listScriptParameterTypes(), "Parameter type.");
        McpAssemblers.addProperty(item, "default_value", "string",
                "Initial value as a string, such as \"10\", \"5.0\", \"MEDIAN\" or \"false\"; "
                + "give one whenever a sensible default exists.");
        McpAssemblers.addProperty(item, "required", "boolean", "Whether a value must be provided, default false.");
        McpAssemblers.addArrayProperty(item, "enum_values", "string",
                "Allowed values, required for ENUM.");
        McpAssemblers.addProperty(item, "min", "number", "Lower bound for INTEGER and DOUBLE.");
        McpAssemblers.addProperty(item, "max", "number", "Upper bound for INTEGER and DOUBLE.");
        McpAssemblers.addProperty(item, "visible", "boolean",
                "Whether the parameter is shown in the UI and accepted by {{run_script}}; default false "
                + "for semantic columns and ORIGINAL_PATH (never visible), true otherwise. A hidden "
                + "parameter gets its default_value.");
        McpAssemblers.addEnumProperty(item, "semantic", api.listSemantics(),
                "For COLUMN_NAME only: the series role whose series name the parameter receives for each "
                + "processed file; the role name itself when the file has no such series. Not combined "
                + "with default_value.");
        McpAssemblers.addRequired(item, "name", "type");
        item.put("additionalProperties", false);
        return item;
    }

    @Override
    public ObjectNode invoke(McpSession session, JsonNode args) throws Exception {
        ScriptSchema schema = new ScriptSchema(
                McpAssemblers.requireString(args, "script"),
                McpAssemblers.getString(args, "display_name"),
                McpAssemblers.getString(args, "description"),
                Nulls.toEmpty(McpAssemblers.getStrings(args, "templates")),
                null,
                Nulls.toEmpty(McpAssemblers.getScriptParameters(args, "parameters")),
                true);
        String code = McpAssemblers.requireString(args, "code");
        boolean overwrite = McpAssemblers.getBoolean(args, "overwrite", false);

        Api.ScriptApi script = api.createScript(schema, code, overwrite);
        return McpAssemblers.text(McpAssemblers.scriptSchema(script.getSchema()));
    }
}
