package com.ugcs.geohammer.service.script;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.undo.FileSnapshot;
import com.ugcs.geohammer.model.undo.UndoFrame;
import com.ugcs.geohammer.model.undo.UndoModel;
import com.ugcs.geohammer.model.undo.UndoSnapshot;
import com.ugcs.geohammer.service.TaskService;
import com.ugcs.geohammer.service.script.env.DependencyImportException;
import com.ugcs.geohammer.service.script.env.ScriptDependencies;
import com.ugcs.geohammer.service.script.execution.EmbeddedScriptExecutor;
import com.ugcs.geohammer.service.script.execution.ExternalScriptExecutor;
import com.ugcs.geohammer.service.script.execution.ScriptExecutor;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Tasks;
import javafx.application.Platform;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
public class ScriptRunner {

	private final ExternalScriptExecutor externalExecutor;

	private final EmbeddedScriptExecutor embeddedExecutor;

	private final ScriptDependencies dependencies;

	private final ScriptPaths scriptPaths;

	private final UndoModel undoModel;

	private final Model model;

	private final TaskService taskService;

	private final ExecutorService executor;

	private final Map<SgyFile, ScriptMetadata> runningByFile = new ConcurrentHashMap<>();

	public ScriptRunner(ExternalScriptExecutor externalExecutor, EmbeddedScriptExecutor embeddedExecutor,
						ScriptDependencies dependencies, ScriptPaths scriptPaths, UndoModel undoModel, Model model,
						TaskService taskService, ExecutorService executor) {
		this.externalExecutor = externalExecutor;
		this.embeddedExecutor = embeddedExecutor;
		this.dependencies = dependencies;
		this.scriptPaths = scriptPaths;
		this.undoModel = undoModel;
		this.model = model;
		this.taskService = taskService;
		this.executor = executor;
	}

	public CompletableFuture<String> submit(List<SgyFile> sgyFiles, ScriptMetadata metadata,
	                                       Map<String, String> params) {
		Check.notNull(sgyFiles);
		Check.notNull(metadata);
		Check.notNull(params);
		// embedded scripts share one thread: the calling script would wait for itself
		if (metadata.embedded() && embeddedExecutor.isCalledByScript()) {
			throw new IllegalStateException("Script '" + metadata.displayName()
					+ "' cannot be run from an embedded script");
		}

		List<SgyFile> files;
		try {
			files = markRunning(sgyFiles, metadata);
		} catch (ScriptExecutionException e) {
			return CompletableFuture.failedFuture(e);
		}
		CompletableFuture<String> future = Tasks.submitCompletable(executor, () -> {
			try {
				return executeOnFiles(files, metadata, params);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new CancellationException();
			} catch (Exception e) {
				// a cancel interrupts the run, which also fails interruptible IO
				if (Thread.currentThread().isInterrupted()) {
					throw new CancellationException();
				}
				if (e instanceof ScriptExecutionException scriptExecutionException) {
					throw scriptExecutionException;
				}
				throw new ScriptExecutionException("Script '" + metadata.displayName() + "' failed: "
						+ (e.getMessage() != null ? e.getMessage() : e.toString()), "", e);
			}
		});
		future.whenComplete((output, e) -> clearRunning(files, metadata));
		taskService.registerTask(future, buildTaskName(metadata, files));
		return future;
	}

	public @Nullable ScriptMetadata getRunningScript(@Nullable SgyFile sgyFile) {
		return sgyFile != null ? runningByFile.get(sgyFile) : null;
	}

	private List<SgyFile> markRunning(List<SgyFile> sgyFiles, ScriptMetadata metadata) throws ScriptExecutionException {
		List<SgyFile> files = new ArrayList<>(sgyFiles.size());
		for (SgyFile sgyFile : sgyFiles) {
			ScriptMetadata other = runningByFile.putIfAbsent(sgyFile, metadata);
			if (other != null) {
				clearRunning(files, metadata);
				String fileName = sgyFile.getFile() != null ? " on " + sgyFile.getFile().getName() : "";
				throw new ScriptExecutionException("Script '" + other.displayName() + "' is still running" + fileName
						+ "; wait for it to finish and run the script again", "");
			}
			files.add(sgyFile);
		}
		return files;
	}

	private String executeOnFiles(List<SgyFile> files, ScriptMetadata metadata, Map<String, String> params)
			throws IOException, InterruptedException, DependencyImportException, ScriptExecutionException {
		File scriptFile = scriptPaths.findScriptFile(metadata.filename()).toFile();
		dependencies.prepare(metadata, scriptFile);
		ScriptExecutor scriptExecutor = metadata.embedded() ? embeddedExecutor : externalExecutor;
		List<UndoSnapshot> snapshots = new ArrayList<>(files.size());
		StringBuilder output = new StringBuilder();
		try {
			for (SgyFile sgyFile : files) {
				if (Thread.interrupted()) {
					throw new InterruptedException();
				}
				String fileOutput = executeOnFile(scriptExecutor, sgyFile, scriptFile, metadata, params, snapshots);
				if (!output.isEmpty() && !fileOutput.isEmpty()) {
					output.append(System.lineSeparator());
				}
				output.append(fileOutput);
			}
		} finally {
			if (!snapshots.isEmpty()) {
				undoModel.push(new UndoFrame(snapshots));
			}
		}
		return output.toString();
	}

	private String executeOnFile(ScriptExecutor executor, SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
								 Map<String, String> params, List<UndoSnapshot> snapshots)
			throws InterruptedException, ScriptExecutionException {
		long version = sgyFile.getVersion();
		FileSnapshot<?> snapshot = createSnapshot(sgyFile, metadata);
		try {
			return executor.execute(sgyFile, scriptFile, metadata, params);
		} finally {
			if (sgyFile.getVersion() == version) {
				snapshot.discard();
			} else {
				snapshots.add(snapshot);
				Platform.runLater(() -> model.reload(sgyFile));
			}
		}
	}

	private void clearRunning(List<SgyFile> files, ScriptMetadata metadata) {
		for (SgyFile sgyFile : files) {
			runningByFile.remove(sgyFile, metadata);
		}
	}

	private FileSnapshot<?> createSnapshot(SgyFile sgyFile, ScriptMetadata metadata) {
		if (sgyFile instanceof TraceFile traceFile && !metadata.hasLineParameter()) {
			return traceFile.createSnapshotWithTraces();
		}
		return sgyFile.createSnapshot();
	}

	private String buildTaskName(ScriptMetadata scriptMetadata, List<SgyFile> files) {
		String taskName = "Running script " + scriptMetadata.displayName();
		if (files.size() == 1 && files.getFirst().getFile() != null) {
			return taskName + ": " + files.getFirst().getFile().getName();
		}
		return taskName + " on " + files.size() + " files";
	}
}
