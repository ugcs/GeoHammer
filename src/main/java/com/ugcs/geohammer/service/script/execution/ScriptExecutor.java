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

public abstract class ScriptExecutor {

	public final void execute(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
	                          Map<String, String> parameters, Consumer<String> onOutput)
			throws InterruptedException, ScriptExecutionException {
		try {
			runScript(sgyFile, scriptFile, metadata, parameters, onOutput);
		} catch (InterruptedException e) {
			throw e;
		} catch (Exception e) {
			throw new ScriptExecutionException(buildErrorMessage(metadata, e), e);
		}
	}

	protected abstract void runScript(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
	                                  Map<String, String> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException, ScriptValidationException;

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
