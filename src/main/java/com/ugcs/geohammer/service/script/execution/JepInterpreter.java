package com.ugcs.geohammer.service.script.execution;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.OperatingSystemUtils;
import jep.JepConfig;
import jep.JepException;
import jep.MainInterpreter;
import jep.PyConfig;
import jep.SharedInterpreter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JepInterpreter {

	private static final Logger log = LoggerFactory.getLogger(JepInterpreter.class);

	private static final ScriptOutputRouter output = new ScriptOutputRouter();

	private static boolean isJepConfigured;

	private final PythonEnvironment pythonEnvironment;

	public JepInterpreter(PythonEnvironment pythonEnvironment) {
		this.pythonEnvironment = pythonEnvironment;
	}

	public void execute(String code, ScriptContext context, Consumer<String> onOutput) throws InterruptedException {
		Check.notNull(code);
		Check.notNull(context);
		Check.notNull(onOutput);

		configureJep(pythonEnvironment);
		output.connect(onOutput);
		try (SharedInterpreter interpreter = new SharedInterpreter()) {
			interpreter.set("script_context", context);
			interpreter.exec(code);
		} catch (JepException e) {
			throw new IllegalStateException(e.getMessage(), e);
		} finally {
			output.disconnect();
		}
		if (Thread.interrupted()) {
			throw new InterruptedException("Script cancelled");
		}
	}

	private static synchronized void configureJep(PythonEnvironment pythonEnvironment) {
		if (isJepConfigured) {
			return;
		}
		log.info("Starting embedded Python from {}", pythonEnvironment.getHome());
		if (OperatingSystemUtils.isWindows()) {
			// Windows does not search the Python home for the library that jep.dll depends on
			System.load(pythonEnvironment.getWindowsPythonLibrary().toString());
		}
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
		// on a thread nobody interrupts: Jep crashes when the start is interrupted
		CompletableFuture.runAsync(() -> new SharedInterpreter().close()).join();
	}
}
