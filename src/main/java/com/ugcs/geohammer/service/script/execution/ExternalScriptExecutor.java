package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.model.undo.FileSnapshot;
import com.ugcs.geohammer.model.undo.UndoFrame;
import com.ugcs.geohammer.model.undo.UndoModel;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.service.script.source.TemporaryCopyService;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutor;
import org.springframework.stereotype.Service;

@Service
public class ExternalScriptExecutor extends ScriptExecutor {

	private final CommandExecutor commandExecutor;

	private final PythonEnvironment pythonEnvironment;

	private final ScriptPaths scriptPaths;

	private final TemporaryCopyService temporaryCopyService;

	private final UndoModel undoModel;

	private final EventSender eventSender;

	private final EventsFactory eventsFactory;

	public ExternalScriptExecutor(CommandExecutor commandExecutor, PythonEnvironment pythonEnvironment,
	                             ScriptPaths scriptPaths, TemporaryCopyService temporaryCopyService,
	                             UndoModel undoModel, EventSender eventSender, EventsFactory eventsFactory) {
		this.commandExecutor = commandExecutor;
		this.pythonEnvironment = pythonEnvironment;
		this.scriptPaths = scriptPaths;
		this.temporaryCopyService = temporaryCopyService;
		this.undoModel = undoModel;
		this.eventSender = eventSender;
		this.eventsFactory = eventsFactory;
	}

	@Override
	protected void runScript(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
			Map<String, String> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException, ScriptValidationException {
		Check.notNull(sgyFile);
		Check.notNull(scriptFile);
		Check.notNull(metadata);

		IndexRange lineRange = metadata.getLineRange(sgyFile, parameters);
		eventSender.send(eventsFactory.createScriptExecutionStartedEvent(metadata.filename()));
		File tempFile = temporaryCopyService.create(sgyFile, lineRange);
		try {
			Map<String, String> resolvedParameters = metadata.resolveParameters(sgyFile, parameters);
			Command command = buildCommand(scriptFile, metadata, resolvedParameters, tempFile);
			commandExecutor.execute(command, onOutput);
			if (Thread.interrupted()) {
				throw new InterruptedException("Script cancelled");
			}

			if (!metadata.hasLineParameter()) {
				loadBackWithUndo(sgyFile, tempFile);
			}
		} finally {
			temporaryCopyService.delete(tempFile);
		}
	}

	private void loadBackWithUndo(SgyFile sgyFile, File tempFile) throws IOException {
		long version = sgyFile.getVersion();
		FileSnapshot<?> snapshot = sgyFile instanceof TraceFile traceFile
				? traceFile.createSnapshotWithTraces()
				: sgyFile.createSnapshot();
		try {
			temporaryCopyService.loadBack(sgyFile, tempFile);
		} finally {
			if (sgyFile.getVersion() != version) {
				undoModel.push(UndoFrame.of(snapshot));
			} else if (snapshot != null) {
				snapshot.discard();
			}
		}
	}

	private Command buildCommand(File scriptFile, ScriptMetadata metadata,
	                             Map<String, String> resolvedParameters, File tempFile) {
		List<String> args = new ArrayList<>();
		args.add(scriptFile.getPath());
		args.add(tempFile.getAbsolutePath());
		appendArgs(args, metadata, resolvedParameters);
		return pythonEnvironment.createCommand(args)
				.withVariable("PYTHONPATH", scriptPaths.getScriptsPath().toString());
	}

	private static void appendArgs(List<String> args, ScriptMetadata metadata, Map<String, String> values) {
		for (Map.Entry<String, String> entry : values.entrySet()) {
			String name = entry.getKey();
			String value = entry.getValue();
			if (metadata.isBooleanParameter(name)) {
				if (Boolean.parseBoolean(value)) {
					args.add("--" + name);
				}
			} else {
				args.add("--" + name);
				args.add(value);
			}
		}
	}
}
