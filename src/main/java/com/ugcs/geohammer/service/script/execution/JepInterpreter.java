package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.util.Check;
import jakarta.annotation.PreDestroy;
import jep.JepConfig;
import jep.JepException;
import jep.MainInterpreter;
import jep.PyConfig;
import jep.SharedInterpreter;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JepInterpreter {

	private static final Logger log = LoggerFactory.getLogger(JepInterpreter.class);

	private static final LineOutputStream output = new LineOutputStream();

	private static boolean isJepConfigured;

	private final PythonEnvironment pythonEnvironment;

	// thread of the running script, null when no script runs
	private volatile @Nullable Thread scriptThread;

	private final ExecutorService jepThread = Executors.newSingleThreadExecutor(
			runnable -> new Thread(runnable, "jep"));

	public JepInterpreter(PythonEnvironment pythonEnvironment) {
		this.pythonEnvironment = pythonEnvironment;
	}

	public void execute(File scriptFile, ScriptContext context, Consumer<String> onOutput) throws InterruptedException {
		Check.notNull(scriptFile);
		Check.notNull(context);
		Check.notNull(onOutput);

		CompletableFuture<Void> result = CompletableFuture.runAsync(
				() -> runScript(scriptFile, context, onOutput), jepThread);
		try {
			result.join();
		} catch (CompletionException e) {
			throw e.getCause() instanceof RuntimeException failure ? failure : e;
		}
		if (Thread.interrupted()) {
			throw new InterruptedException("Script cancelled");
		}
	}

	public boolean isCalledByScript() {
		return Thread.currentThread() == scriptThread;
	}

	private void runScript(File scriptFile, ScriptContext context, Consumer<String> onOutput) {
		configureJep(pythonEnvironment);
		output.connect(onOutput);
		scriptThread = Thread.currentThread();
		try (SharedInterpreter interpreter = new SharedInterpreter()) {
			interpreter.set("script_context", context);
			interpreter.runScript(scriptFile.getAbsolutePath());
		} catch (JepException e) {
			throw new IllegalStateException(e.getMessage(), e);
		} finally {
			scriptThread = null;
			output.disconnect();
		}
	}

	private static void configureJep(PythonEnvironment pythonEnvironment) {
		if (isJepConfigured) {
			return;
		}
		log.info("Starting embedded Python from {}", pythonEnvironment.getHome());
		MainInterpreter.setJepLibraryPath(pythonEnvironment.getJepLibrary().toString());
		MainInterpreter.setInitParams(PyConfig.python()
				.setHome(pythonEnvironment.getHome().toString())
				.setUseEnvironment(false)
				.setUserSiteDirectory(false)
				.setWriteBytecode(false));
		SharedInterpreter.setConfig(new JepConfig()
				.addIncludePaths(pythonEnvironment.getUserSitePackages().toString())
				.redirectStdout(output)
				.redirectStdErr(output));
		isJepConfigured = true;
	}

	@PreDestroy
	public void shutdown() {
		jepThread.shutdownNow();
	}
}
