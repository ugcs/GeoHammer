package com.ugcs.geohammer.service.script;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.model.FileManager;
import com.ugcs.geohammer.service.TaskService;
import com.ugcs.geohammer.service.script.env.ScriptDependencies;
import com.ugcs.geohammer.service.script.execution.EmbeddedScriptExecutor;
import com.ugcs.geohammer.service.script.execution.ExternalScriptExecutor;
import com.ugcs.geohammer.service.script.execution.JepInterpreter;
import com.ugcs.geohammer.service.script.execution.ScriptExecutor;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.CommandExecutionException;
import com.ugcs.geohammer.util.Tasks;
import org.springframework.stereotype.Service;

@Service
public class ScriptRunner {

	private static final String CODE_DISPLAY_NAME = "Script code";

	private final ExternalScriptExecutor externalExecutor;

	private final EmbeddedScriptExecutor embeddedExecutor;

	private final JepInterpreter jepInterpreter;

	private final ScriptDependencies dependencies;

	private final ScriptPaths scriptPaths;

	private final FileManager fileManager;

	private final TaskService taskService;

	private final ExecutorService executor;

	private final EventSender eventSender;

	private final EventsFactory eventsFactory;

	public ScriptRunner(ExternalScriptExecutor externalExecutor, EmbeddedScriptExecutor embeddedExecutor,
						JepInterpreter jepInterpreter, ScriptDependencies dependencies, ScriptPaths scriptPaths,
						FileManager fileManager, TaskService taskService, ExecutorService executor,
						EventSender eventSender, EventsFactory eventsFactory) {
		this.externalExecutor = externalExecutor;
		this.embeddedExecutor = embeddedExecutor;
		this.jepInterpreter = jepInterpreter;
		this.dependencies = dependencies;
		this.scriptPaths = scriptPaths;
		this.fileManager = fileManager;
		this.taskService = taskService;
		this.executor = executor;
		this.eventSender = eventSender;
		this.eventsFactory = eventsFactory;
	}

	public CompletableFuture<Void> submit(String script, Map<String, Object> parameters, Consumer<String> onOutput) {
		Check.notNull(script);
		Check.notNull(parameters);
		Check.notNull(onOutput);
		checkNotCalledByScript();

		return submitRun(CODE_DISPLAY_NAME, "Running script code", () -> {
			dependencies.prepare(script);
			embeddedExecutor.execute(script, parameters, onOutput);
			return null;
		});
	}

	public CompletableFuture<Void> submit(ScriptMetadata metadata, Map<String, Object> parameters,
	                                     Consumer<String> onOutput) {
		Check.notNull(metadata);
		Check.notNull(parameters);
		Check.notNull(onOutput);
		Object sourcePath = Check.notNull(parameters.get(ScriptParameter.SOURCE_PATH));
		if (metadata.embedded()) {
			checkNotCalledByScript();
		}

		ScriptExecutor scriptExecutor = metadata.embedded() ? embeddedExecutor : externalExecutor;
		File source = new File(sourcePath.toString());
		String taskName = "Running script " + metadata.displayName() + ": " + source.getName();
		return submitRun(metadata.displayName(), taskName, () -> {
			Path scriptPath = scriptPaths.findScriptFile(metadata.filename());
			dependencies.prepare(metadata, scriptPath.toFile());
			SgyFile sgyFile = fileManager.getFile(source);
			if (sgyFile == null) {
				throw new IllegalArgumentException("File is not open: " + source);
			}
			Map<String, Object> resolvedParameters = metadata.resolveParameters(sgyFile, parameters);
			eventSender.send(eventsFactory.createScriptExecutionStartedEvent(metadata.filename()));
			scriptExecutor.execute(Files.readString(scriptPath), resolvedParameters, onOutput);
			return null;
		});
	}

	// embedded scripts share one thread: the calling script would wait for itself
	private void checkNotCalledByScript() {
		Check.condition(!jepInterpreter.isCalledByScript(), "An embedded script cannot run another embedded script");
	}

	private CompletableFuture<Void> submitRun(String displayName, String taskName, Callable<Void> run) {
		CompletableFuture<Void> future = Tasks.submitCompletable(executor, () -> {
			try {
				return run.call();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new CancellationException();
			} catch (Exception e) {
				// a cancel interrupts the run, which also fails interruptible IO
				if (Thread.currentThread().isInterrupted()) {
					throw new CancellationException();
				}
				throw new ScriptExecutionException(buildErrorMessage(displayName, e), e);
			}
		});
		taskService.registerTask(future, taskName);
		return future;
	}

	private static String buildErrorMessage(String displayName, Exception e) {
		if (e instanceof CommandExecutionException commandExecutionException) {
			return "Script '" + displayName + "' failed with exit code "
					+ commandExecutionException.getExitCode() + ".";
		}
		return "Script '" + displayName + "' failed: " + (e.getMessage() != null ? e.getMessage() : e.toString());
	}
}
