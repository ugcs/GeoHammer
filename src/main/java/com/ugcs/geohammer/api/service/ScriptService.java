package com.ugcs.geohammer.api.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.service.script.ScriptRunner;
import com.ugcs.geohammer.service.script.env.ScriptDependencies;
import com.ugcs.geohammer.service.script.loader.ScriptMetadataLoader;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import com.ugcs.geohammer.util.Templates;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

@Service
public class ScriptService {

    private static final String PYTHON_EXTENSION = ".py";

    private static final String METADATA_EXTENSION = ".json";

    private static final Pattern SCRIPT_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    private static final int MAX_OUTPUT_LENGTH = 20000;

    private final ScriptRunner scriptRunner;

    private final ScriptMetadataLoader scriptMetadataLoader;

    private final ScriptPaths scriptPaths;

    private final ScriptDependencies scriptDependencies;

    // optional metadata fields that are not set are left out of the file
    private final ObjectMapper mapper = new ObjectMapper()
            .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);

    public ScriptService(
            ScriptRunner scriptRunner,
            ScriptMetadataLoader scriptMetadataLoader,
            ScriptPaths scriptPaths,
            ScriptDependencies scriptDependencies) {
        this.scriptRunner = Check.notNull(scriptRunner);
        this.scriptMetadataLoader = Check.notNull(scriptMetadataLoader);
        this.scriptPaths = Check.notNull(scriptPaths);
        this.scriptDependencies = Check.notNull(scriptDependencies);
    }

    public List<ScriptMetadata> listScripts() throws IOException {
        return scriptMetadataLoader.loadScriptMetadata();
    }

    public ScriptMetadata requireScript(String scriptName) throws IOException {
        Check.notEmpty(scriptName, "Script name not specified");

        String fileName = scriptName.endsWith(PYTHON_EXTENSION)
                ? scriptName
                : scriptName + PYTHON_EXTENSION;
        List<ScriptMetadata> scripts = listScripts();
        for (ScriptMetadata script : scripts) {
            if (script.filename().equalsIgnoreCase(fileName)
                    || script.displayName().equalsIgnoreCase(scriptName)) {
                return script;
            }
        }
        throw new IllegalArgumentException("Script not found: " + scriptName
                + "; available scripts: " + String.join(", ", toScriptNames(scripts)));
    }

    private List<String> toScriptNames(List<ScriptMetadata> scripts) {
        scripts = Nulls.toEmpty(scripts);
		List<String> scriptNames = new ArrayList<>(scripts.size());
        for (ScriptMetadata script : scripts) {
            scriptNames.add(script.filename());
        }
        return scriptNames;
    }

    public String getCode(ScriptMetadata script) throws IOException {
        Path path = scriptPaths.getUserScriptsPath().resolve(script.filename());
        if (!Files.isRegularFile(path)) {
            path = scriptPaths.getScriptsPath().resolve(script.filename());
        }
        return Files.readString(path);
    }

    private void checkCreate(ScriptMetadata script, String code) {
        Check.notNull(script);
        Check.notEmpty(script.filename(), "Script name not specified");
        Check.condition(script.filename().endsWith(PYTHON_EXTENSION),
                "Script file name must end with " + PYTHON_EXTENSION);
        Check.condition(SCRIPT_NAME_PATTERN.matcher(FileNames.removeExtension(script.filename())).matches(),
                "Script name may contain only letters, digits, underscore and dash");
        for (ScriptParameter parameter : Nulls.toEmpty(script.parameters())) {
            parameter.validate();
        }
        Check.notEmpty(code, "Script code not specified");
    }

    public ScriptMetadata createScript(ScriptMetadata script, String code, boolean overwrite) throws IOException {
        checkCreate(script, code);

        Path scriptsPath = scriptPaths.getUserScriptsPath();
        Path codeFile = scriptsPath.resolve(script.filename());
        Path metadataFile = scriptsPath.resolve(
                FileNames.removeExtension(script.filename()) + METADATA_EXTENSION);
        if (!overwrite && (Files.exists(codeFile) || Files.exists(metadataFile))) {
            throw new IllegalArgumentException(String.format(
                    "Script %s already exists; set overwrite to replace it",
                    script.filename()));
        }
		String metadata = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(script);
        Files.createDirectories(scriptsPath);
        Files.writeString(codeFile, code);
        Files.writeString(metadataFile, metadata);
        scriptDependencies.removeRequirements(codeFile.toFile());
        return script;
    }

    private void checkRun(ScriptMetadata script, Map<String, String> parameters, List<SgyFile> files) {
        Check.notNull(script);

        Map<String, String> givenParameters = Nulls.toEmpty(parameters);
        for (ScriptParameter parameter : Nulls.toEmpty(script.parameters())) {
            Check.condition(parameter.isVisible() || !givenParameters.containsKey(parameter.name()),
                    "Parameter '" + parameter.name() + "' is set by GeoHammer and cannot be passed");
        }
        try {
            script.validateParameters(givenParameters);
        } catch (ScriptValidationException e) {
            throw new IllegalArgumentException(e.getMessage());
        }

        for (SgyFile file : files) {
            if (!canRunOnFile(script, file)) {
                throw new IllegalArgumentException(String.format(
                        "File %s template is not supported by script %s",
                        file.getFile(),
                        script.filename()));
            }
        }
    }

    private boolean canRunOnFile(ScriptMetadata script, SgyFile file) {
        Check.notNull(script);
        Check.notNull(file);

        String templateName = Templates.getTemplateName(file);
        if (Strings.isNullOrEmpty(templateName)) {
            return true;
        }
        for (String scriptTemplateName : Nulls.toEmpty(script.templates())) {
            if (Strings.equalsIgnoreCase(scriptTemplateName, templateName)) {
                return true;
            }
            if (Strings.equalsIgnoreCase(scriptTemplateName, "csv") && file instanceof CsvFile) {
                return true;
            }
        }
        return false;
    }

    public Result<String> runScript(ScriptMetadata script, Map<String, String> parameters, List<SgyFile> files) {
        checkRun(script, parameters, files);

        StringBuilder output = new StringBuilder();
        for (SgyFile file : files) {
            Map<String, Object> fileParameters = new HashMap<>(Nulls.toEmpty(parameters));
            fileParameters.put(ScriptParameter.SOURCE_PATH, Check.notNull(file.getFile()).getAbsolutePath());
            Exception error = awaitRun(scriptRunner.submit(script, fileParameters, line -> appendOutput(output, line)));
            if (error != null) {
                return new Result<>(getOutputTail(output), error);
            }
        }
        return Result.success(getOutputTail(output));
    }

    public Result<String> runScriptCode(String code) {
        Check.notEmpty(code, "Script code not specified");

        StringBuilder output = new StringBuilder();
        Exception error = awaitRun(scriptRunner.submit(code, Map.of(), line -> appendOutput(output, line)));
        return new Result<>(getOutputTail(output), error);
    }

    // returns the error of a failed run
    private static @Nullable Exception awaitRun(Future<Void> future) {
        ScriptExecutionException error = null;
        try {
            Tasks.awaitCompletion(future);
        } catch (CompletionException e) {
            if (!(e.getCause() instanceof ScriptExecutionException executionError)) {
                throw e;
            }
            error = executionError;
        } finally {
            // an interruption of the calling thread cancels the run
            future.cancel(true);
        }
        // the reload of the changed file is queued on the FX thread
        Tasks.submitOnFxAndAwait(() -> {});
        return error;
    }

    private static void appendOutput(StringBuilder output, String line) {
        output.append(line).append('\n');
        if (output.length() > 2 * MAX_OUTPUT_LENGTH) {
            output.delete(0, output.length() - MAX_OUTPUT_LENGTH);
        }
    }

    private static String getOutputTail(StringBuilder output) {
        String tail = output.length() > MAX_OUTPUT_LENGTH
                ? "..." + output.substring(output.length() - MAX_OUTPUT_LENGTH)
                : output.toString();
        return tail.strip();
    }
}
