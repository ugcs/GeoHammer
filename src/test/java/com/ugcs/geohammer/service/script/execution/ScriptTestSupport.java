package com.ugcs.geohammer.service.script.execution;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.util.CommandExecutor;
import com.ugcs.geohammer.view.status.Status;

import static org.junit.jupiter.api.Assumptions.abort;

public final class ScriptTestSupport {

	private static final String NUMPY = "numpy";

	public static final Status IGNORED_STATUS = new Status() {
		@Override
		public void showProgressText(String txt) {
		}

		@Override
		public void showMessage(String message, String source) {
		}
	};

	private ScriptTestSupport() {
	}

	public static PythonEnvironment installPython() throws IOException, InterruptedException {
		PythonEnvironment python = new PythonEnvironment(IGNORED_STATUS);
		prepareOrSkip(python);
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			new CommandExecutor(executor).execute(python.createCommand(List.of("-m", "pip", "install", "--user",
					"-c", python.getConstraintsFile().toString(), NUMPY)), null);
		}
		return python;
	}

	public static void prepareOrSkip(PythonEnvironment python) throws IOException {
		try {
			python.prepare();
		} catch (FileNotFoundException e) {
			abort(e.getMessage());
		}
	}
}
