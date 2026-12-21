package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.util.CommandExecutionException;
import com.ugcs.geohammer.view.status.Status;

public abstract class ScriptExecutor {

	private final Status status;

	protected ScriptExecutor(Status status) {
		this.status = status;
	}

	public final String execute(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
	                            Map<String, String> parameters) throws InterruptedException, ScriptExecutionException {
		StringBuilder output = new StringBuilder();
		try {
			execute(sgyFile, scriptFile, metadata, parameters, line -> addOutput(output, line, metadata));
		} catch (InterruptedException e) {
			throw e;
		} catch (Exception e) {
			throw new ScriptExecutionException(buildErrorMessage(metadata, e), output.toString(), e);
		}
		return output.toString();
	}

	protected abstract void execute(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
	                                Map<String, String> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException, ScriptValidationException;

	private void addOutput(StringBuilder output, String line, ScriptMetadata metadata) {
		if (!output.isEmpty()) {
			output.append(System.lineSeparator());
		}
		output.append(line);
		if (!line.isEmpty()) {
			status.showMessage(line, metadata.displayName());
		}
	}

	private static String buildErrorMessage(ScriptMetadata metadata, Exception e) {
		if (e instanceof ScriptValidationException) {
			return e.getMessage();
		}
		if (e instanceof CommandExecutionException commandExecutionException) {
			return "Script '" + metadata.displayName() + "' failed with exit code "
					+ commandExecutionException.getExitCode() + ".";
		}
		return "Script '" + metadata.displayName() + "' failed: "
				+ (e.getMessage() != null ? e.getMessage() : e.toString());
	}
}
