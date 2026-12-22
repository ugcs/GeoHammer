package com.ugcs.geohammer.api.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.service.script.ScriptRunner;
import com.ugcs.geohammer.service.script.env.ScriptDependencies;
import com.ugcs.geohammer.service.script.execution.JepInterpreter;
import com.ugcs.geohammer.service.script.loader.ScriptMetadataLoader;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import com.ugcs.geohammer.util.Templates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

@Service
public class ScriptService {

    private static final Logger log = LoggerFactory.getLogger(ScriptService.class);

    private static final String PYTHON_EXTENSION = ".py";

    private static final String METADATA_EXTENSION = ".json";

    private static final Pattern SCRIPT_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    private static final int MAX_OUTPUT_LENGTH = 20000;

    private static final String CODE_DIRECTORY_PREFIX = "geohammer-script-";

    // top-level modules that only the embedded interpreter provides: jep and the roots of Java packages
    private static final List<String> EMBEDDED_MODULES = List.of("jep", "java", "javax", "com", "org");

    // describes code that is not a stored script to the dependency check
    private static final ScriptMetadata CODE_METADATA = new ScriptMetadata(
            "script_code.py", "Script code", null, List.of(), List.of(), null, true, false);

    private final ScriptRunner scriptRunner;

    private final ScriptMetadataLoader scriptMetadataLoader;

    private final ScriptPaths scriptPaths;

    private final ScriptDependencies scriptDependencies;

    private final JepInterpreter jepInterpreter;

    // optional metadata fields that are not set are left out of the file
    private final ObjectMapper mapper = new ObjectMapper()
            .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);

    public ScriptService(
            ScriptRunner scriptRunner,
            ScriptMetadataLoader scriptMetadataLoader,
            ScriptPaths scriptPaths,
            ScriptDependencies scriptDependencies,
            JepInterpreter jepInterpreter) {
        this.scriptRunner = Check.notNull(scriptRunner);
        this.scriptMetadataLoader = Check.notNull(scriptMetadataLoader);
        this.scriptPaths = Check.notNull(scriptPaths);
        this.scriptDependencies = Check.notNull(scriptDependencies);
        this.jepInterpreter = Check.notNull(jepInterpreter);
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
            ScriptMetadata runningScript = scriptRunner.getRunningScript(file);
            if (runningScript != null) {
                throw new IllegalStateException(String.format(
                        "File %s is already processing by script %s",
                        file.getFile(),
                        runningScript.filename()));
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
        Future<Void> future = scriptRunner.submit(files, script, Nulls.toEmpty(parameters),
                line -> appendOutput(output, line));
        Result<String> result;
        try {
            Tasks.awaitCompletion(future);
            result = Result.success(getOutputTail(output));
        } catch (CompletionException e) {
            if (!(e.getCause() instanceof ScriptExecutionException error)) {
                throw e;
            }
            result = new Result<>(getOutputTail(output), error);
        } finally {
            // an interruption of the calling thread cancels the run
            future.cancel(true);
        }
        // the runner queues the reload of the changed files on the FX thread
        Tasks.submitOnFxAndAwait(() -> {});
        return result;
    }

    // runs code that is not a stored script inside the app, on the calling thread;
    // the code reaches open files through the API of the context
    public Result<String> runScriptCode(String code, ScriptContext context) throws IOException, InterruptedException {
        Check.notEmpty(code, "Script code not specified");
        Check.notNull(context);
        // embedded scripts share one thread: the calling script would wait for itself
        Check.condition(!jepInterpreter.isCalledByScript(), "Script code cannot be run from an embedded script");

        StringBuilder output = new StringBuilder();
        // a folder of its own: the dependency check writes its files next to the script
        Path directory = Files.createTempDirectory(CODE_DIRECTORY_PREFIX);
        try {
            File codeFile = directory.resolve(CODE_METADATA.filename()).toFile();
            Files.writeString(codeFile.toPath(), code);
            // the dependency check runs outside the app, where these modules cannot be imported;
            // it takes a module of the script folder as a local one and does not install it
            for (String module : EMBEDDED_MODULES) {
                Files.createFile(directory.resolve(module + PYTHON_EXTENSION));
            }
            scriptDependencies.prepare(CODE_METADATA, codeFile);
            jepInterpreter.execute(codeFile, context, line -> appendOutput(output, line));
            return Result.success(getOutputTail(output));
        } catch (InterruptedException e) {
            throw e;
        } catch (Exception e) {
            return new Result<>(getOutputTail(output), e);
        } finally {
            try {
                FileSystemUtils.deleteRecursively(directory);
            } catch (IOException e) {
                log.warn("Cannot delete temporary folder {}", directory, e);
            }
        }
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
