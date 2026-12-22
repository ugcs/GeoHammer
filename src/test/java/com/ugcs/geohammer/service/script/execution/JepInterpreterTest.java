package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.source.DataSource;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JepInterpreterTest {

	private static final long OUTPUT_TIMEOUT_SECONDS = 60;

	@TempDir
	Path scriptsDirectory;

	private final List<String> output = new CopyOnWriteArrayList<>();

	private JepInterpreter interpreter;

	@BeforeEach
	void setUp() throws Exception {
		PythonEnvironment pythonEnvironment = ScriptTestSupport.installPython();
		interpreter = new JepInterpreter(pythonEnvironment);
	}

	@AfterEach
	void tearDown() {
		if (interpreter != null) {
			interpreter.shutdown();
		}
	}

	@Test
	void outputOfStderrThreadsAndLastLineGoesToOutput() throws Exception {
		execute("""
				import sys, threading
				print('строка')
				sys.stderr.write('error\\n')
				thread = threading.Thread(target=lambda: print('from thread'))
				thread.start()
				thread.join()
				print('last', end='')
				""", createContext());

		assertEquals(List.of("строка", "error", "from thread", "last"), output);
	}

	@Test
	void outputArrivesWhileScriptRuns() throws Exception {
		Path flag = scriptsDirectory.resolve("flag");
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread thread = startExecution("""
				import os, time
				print('started')
				while not os.path.exists(%s):
				    time.sleep(0.01)
				print('done')
				""".formatted("r'" + flag + "'"), failure);

		waitForOutput("started");
		assertEquals(List.of("started"), output);
		Files.createFile(flag);
		thread.join();

		assertNull(failure.get());
		assertEquals(List.of("started", "done"), output);
	}

	@Test
	void outputOfFinishedScriptDoesNotReachNextScript() throws Exception {
		execute("print('first')", createContext());
		List<String> next = new CopyOnWriteArrayList<>();

		interpreter.execute(writeScript("print('second')"), createContext(), next::add);

		assertEquals(List.of("first"), output);
		assertEquals(List.of("second"), next);
	}

	@Test
	void scriptRunsAsMain() throws Exception {
		execute("print(__name__)", createContext());

		assertEquals(List.of("__main__"), output);
	}

	@Test
	void callFromScriptIsRecognized() throws Exception {
		DataSource source = new DataSource("test.csv", new ValueRange(0, 1));

		execute("print(script_context.params()['interpreter'].isCalledByScript())",
				new ScriptContext(null, List.of(source), Map.of("interpreter", interpreter)));

		assertEquals(List.of("True"), output);
		assertFalse(interpreter.isCalledByScript());
	}

	@Test
	void exceptionFailsRunWithPythonMessage() throws Exception {
		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> execute("x = 1\nraise ValueError('window too large')", createContext()));

		assertEquals("<class 'ValueError'>: window too large", e.getMessage());
		assertEquals(List.of(), output);
	}

	@Test
	void interruptWaitsForScriptToEnd() throws Exception {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread thread = startExecution("""
				import time
				time.sleep(0.2)
				print('done')
				""", failure);

		thread.interrupt();
		thread.join();

		assertInstanceOf(InterruptedException.class, failure.get());
		assertEquals(List.of("done"), output);

		output.clear();
		execute("print('again')", createContext());
		assertEquals(List.of("again"), output);
	}

	// Jep keeps the Python home of its first start, so the probe goes into the shared user site
	@Test
	void importsModuleFromUserSite() throws Exception {
		PythonEnvironment pythonEnvironment = ScriptTestSupport.installPython();
		Path probe = pythonEnvironment.getUserSitePackages().resolve("geohammer_user_probe.py");
		Files.writeString(probe, "VALUE = 7\n");
		try {
			execute("import geohammer_user_probe\nprint(geohammer_user_probe.VALUE)", createContext());
		} finally {
			Files.delete(probe);
		}

		assertEquals(List.of("7"), output);
	}

	private static ScriptContext createContext() {
		DataSource source = new DataSource("test.csv", new ValueRange(0, 1));
		return new ScriptContext(null, List.of(source), Map.of());
	}

	private void execute(String code, ScriptContext context) throws Exception {
		interpreter.execute(writeScript(code), context, output::add);
	}

	private Thread startExecution(String code, AtomicReference<Throwable> failure) throws Exception {
		File script = writeScript(code);
		ScriptContext context = createContext();
		return Thread.ofPlatform().start(() -> {
			try {
				interpreter.execute(script, context, output::add);
			} catch (Exception e) {
				failure.set(e);
			}
		});
	}

	private File writeScript(String code) throws Exception {
		File script = Files.createTempFile(scriptsDirectory, "script", ".py").toFile();
		Files.writeString(script.toPath(), code);
		return script;
	}

	private void waitForOutput(String line) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(OUTPUT_TIMEOUT_SECONDS);
		while (!output.contains(line)) {
			assertTrue(System.nanoTime() < deadline, "no output: " + line);
			Thread.sleep(10);
		}
	}
}
