package com.ugcs.geohammer.api.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.service.script.ScriptCoordinator;
import com.ugcs.geohammer.service.script.ScriptMetadata;
import com.ugcs.geohammer.service.script.ScriptMetadataLoader;
import com.ugcs.geohammer.service.script.ScriptParameter;
import com.ugcs.geohammer.service.script.ScriptPaths;
import com.ugcs.geohammer.service.script.ScriptRunListener;
import com.ugcs.geohammer.service.script.ScriptValidationException;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import com.ugcs.geohammer.util.Templates;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

@Service
public class ScriptService {

    private static final String PYTHON_EXTENSION = ".py";

    private static final String METADATA_EXTENSION = ".json";

    private static final Pattern SCRIPT_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    private final ScriptCoordinator scriptCoordinator;

    private final ScriptMetadataLoader scriptMetadataLoader;

    private final ScriptPaths scriptPaths;

    // optional metadata fields that are not set are left out of the file
    private final ObjectMapper mapper = new ObjectMapper()
            .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);

    public ScriptService(
            ScriptCoordinator scriptCoordinator,
            ScriptMetadataLoader scriptMetadataLoader,
            ScriptPaths scriptPaths) {
        this.scriptCoordinator = Check.notNull(scriptCoordinator);
        this.scriptMetadataLoader = Check.notNull(scriptMetadataLoader);
        this.scriptPaths = Check.notNull(scriptPaths);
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

        try {
            script.validateRequiredParameters(Nulls.toEmpty(parameters));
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
            ScriptMetadata runningScript = scriptCoordinator.getExecutingScriptMetadata(file);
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

		ScriptListener listener = new ScriptListener();
        Future<Void>  future = scriptCoordinator.submit(files, script, Nulls.toEmpty(parameters),
                listener::appendOutput, listener);

        try {
            Tasks.awaitCompletion(future);
        } finally {
            // an interruption of the calling thread cancels the run
            future.cancel(true);
        }

        return new Result<>(
                listener.getOutputTail(),
                listener.error.get());
    }

    private static final class ScriptListener implements ScriptRunListener {

        private static final int MAX_OUTPUT_LENGTH = 20000;

        private final StringBuilder output = new StringBuilder();

        private final AtomicReference<Exception> error = new AtomicReference<>();

        public String getOutputTail() {
            synchronized (output) {
                String tail = output.length() > MAX_OUTPUT_LENGTH
                        ? "..." + output.substring(output.length() - MAX_OUTPUT_LENGTH)
                        : output.toString();
                return tail.strip();
            }
        }

        public void appendOutput(String line) {
            synchronized (output) {
                output.append(line).append('\n');
                if (output.length() > 2 * MAX_OUTPUT_LENGTH) {
                    output.delete(0, output.length() - MAX_OUTPUT_LENGTH);
                }
            }
        }

        @Override
        public void onRunStarted() {
        }

        @Override
        public void onRunFinished() {
        }

        @Override
        public void onSuccess(ScriptMetadata metadata) {
        }

        @Override
        public void onError(ScriptMetadata metadata, Exception e, String scriptOutput) {
            error.compareAndSet(null, e);
        }

        @Override
        public boolean confirmReinstallDependencies(String moduleName) {
            return true;
        }
    }
}
