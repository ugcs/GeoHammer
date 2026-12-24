package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.ugcs.geohammer.Loader;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.model.FileManager;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.undo.FileSnapshot;
import com.ugcs.geohammer.model.undo.UndoFrame;
import com.ugcs.geohammer.model.undo.UndoModel;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutor;
import com.ugcs.geohammer.util.FileNames;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ExternalScriptExecutor implements ScriptExecutor {

	private static final Logger log = LoggerFactory.getLogger(ExternalScriptExecutor.class);

	private final CommandExecutor commandExecutor;

	private final PythonEnvironment pythonEnvironment;

	private final ScriptPaths scriptPaths;

	private final Loader loader;

	private final UndoModel undoModel;

	private final FileManager fileManager;

	private final Model model;

	public ExternalScriptExecutor(CommandExecutor commandExecutor, PythonEnvironment pythonEnvironment,
	                             ScriptPaths scriptPaths, Loader loader, UndoModel undoModel,
	                             FileManager fileManager, Model model) {
		this.commandExecutor = commandExecutor;
		this.pythonEnvironment = pythonEnvironment;
		this.scriptPaths = scriptPaths;
		this.loader = loader;
		this.undoModel = undoModel;
		this.fileManager = fileManager;
		this.model = model;
	}

	@Override
	public void execute(String script, Map<String, Object> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException {
		Check.notNull(script);
		Check.notNull(parameters);

		String sourcePath = (String) Check.notNull(parameters.get(ScriptParameter.SOURCE_PATH));
		SgyFile sgyFile = Check.notNull(fileManager.getFile(new File(sourcePath)));
		File tempFile = createTempFile(sgyFile);
		try {
			writeCopy(sgyFile, tempFile);
			runProcess(script, parameters, tempFile, onOutput);

			long version = sgyFile.getVersion();
			FileSnapshot<?> snapshot = sgyFile instanceof TraceFile traceFile
					? traceFile.createSnapshotWithTraces()
					: sgyFile.createSnapshot();

			loader.loadFrom(sgyFile, tempFile);

			if (sgyFile.getVersion() != version) {
				undoModel.push(UndoFrame.of(snapshot));
				Platform.runLater(() -> model.reload(sgyFile));
			}
		} finally {
			if (!tempFile.delete()) {
				log.warn("Failed to delete temporary file: {}", tempFile);
			}
		}
	}

	private static File createTempFile(SgyFile sgyFile) throws IOException {
		String fileName = Check.notNull(sgyFile.getFile()).getName();
		String prefix = FileNames.removeExtension(fileName);
		String suffix = "." + FileNames.getExtension(fileName);
		return Files.createTempFile(prefix, suffix).toFile();
	}

	private static void writeCopy(SgyFile sgyFile, File tempFile) throws IOException {
		if (sgyFile instanceof TraceFile) {
			Path source = Check.notNull(sgyFile.getFile()).toPath();
			Files.copy(source, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} else {
			sgyFile.save(tempFile);
		}
	}

	private void runProcess(String script, Map<String, Object> parameters, File tempFile, Consumer<String> onOutput)
			throws IOException, InterruptedException {
		Path scriptPath = Files.createTempFile("script", ".py");
		try {
			Files.writeString(scriptPath, script);
			commandExecutor.execute(buildCommand(scriptPath, parameters, tempFile), onOutput);
			if (Thread.interrupted()) {
				throw new InterruptedException("Script cancelled");
			}
		} finally {
			Files.deleteIfExists(scriptPath);
		}
	}

	private Command buildCommand(Path scriptPath, Map<String, Object> parameters, File tempFile) {
		List<String> args = new ArrayList<>();
		args.add("-P");
		args.add(scriptPath.toString());
		args.add(tempFile.getAbsolutePath());
		appendArgs(args, parameters);
		String modulePath = scriptPaths.getUserScriptsPath() + File.pathSeparator + scriptPaths.getScriptsPath();
		return pythonEnvironment.createCommand(args).withVariable("PYTHONPATH", modulePath);
	}

	private static void appendArgs(List<String> args, Map<String, Object> parameters) {
		for (Map.Entry<String, Object> entry : parameters.entrySet()) {
			String name = entry.getKey();
			Object value = entry.getValue();
			if (name.equals(ScriptParameter.SOURCE_PATH)) {
				continue;
			}
			if (value instanceof Boolean isSet) {
				if (isSet) {
					args.add("--" + name);
				}
				continue;
			}
			args.add("--" + name);
			args.add(value.toString());
		}
	}
}
