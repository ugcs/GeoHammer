package com.ugcs.geohammer.service.script.model;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

public class ScriptExecutionException extends Exception {

	private final String output;

	public ScriptExecutionException(String message, String output) {
		this(message, output, null);
	}

	public ScriptExecutionException(String message, String output, @Nullable Throwable cause) {
		super(message, cause);
		Check.notNull(output);
		this.output = output;
	}

	public String getOutput() {
		return output;
	}
}
