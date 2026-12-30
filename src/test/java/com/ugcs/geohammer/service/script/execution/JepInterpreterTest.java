package com.ugcs.geohammer.service.script.execution;

import java.io.IOException;
import java.lang.reflect.Array;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.ugcs.geohammer.api.domain.ScriptParameter;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import jep.NDArray;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

		interpreter.execute("print('second')", createContext(), next::add);

		assertEquals(List.of("first"), output);
		assertEquals(List.of("second"), next);
	}

	@Test
	void scriptRunsAsMain() throws Exception {
		execute("print(__name__)", createContext());

		assertEquals(List.of("__main__"), output);
	}

	@Test
	void scriptRunsAnotherScript() throws Exception {
		List<String> inner = new CopyOnWriteArrayList<>();
		Runnable runInner = () -> {
			Thread thread = Thread.ofPlatform().start(() -> {
				try {
					interpreter.execute("x = 2\nprint('inner', x)", createContext(), inner::add);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});
			try {
				thread.join();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		};

		execute("""
				x = 1
				print('before')
				script_context.params()['inner'].run()
				print('after', x)
				""", new ScriptContext(null, Map.of("inner", runInner)));

		assertEquals(List.of("before", "after 1"), output);
		assertEquals(List.of("inner 2"), inner);
	}

	@Test
	void pythonFunctionIsPassedAsCallable() throws Exception {
		execute("print(script_context.params()['caller'].call(lambda: 'called'))",
				new ScriptContext(null, Map.of("caller", new Caller())));

		assertEquals(List.of("called"), output);
	}

	@Test
	void pythonListIsPassedAsJavaList() throws Exception {
		execute("print(script_context.params()['converter'].getTypes([1, 2.5, 'a', True, None]))",
				new ScriptContext(null, Map.of("converter", new Converter())));

		assertEquals(List.of("Long, Double, String, Boolean, null"), output);
	}

	@Test
	void pythonDictIsPassedAsJavaMap() throws Exception {
		execute("print(script_context.params()['converter'].getValue({'window': '5'}, 'window'))",
				new ScriptContext(null, Map.of("converter", new Converter())));

		assertEquals(List.of("5"), output);
	}

	@Test
	void javaListAndMapAreReadAsPythonCollections() throws Exception {
		execute("""
				converter = script_context.params()['converter']
				names = converter.getNames()
				print(len(names), names[0], 'b' in names, [name for name in names])
				values = converter.getValues()
				print(values['window'], values.get('window'), values.get('missing'), 'window' in values)
				""", new ScriptContext(null, Map.of("converter", new Converter())));

		assertEquals(List.of("2 a True ['a', 'b']", "5 5 None True"), output);
	}

	@Test
	void javaByteArrayIsTurnedIntoPythonBytesThroughNumpy() throws Exception {
		execute("""
				converter = script_context.params()['converter']
				image = converter.getBytes()
				print(image[0])
				try:
				    bytes(image)
				except ValueError:
				    print('signed')
				array = converter.toNdArray(image)
				print(array.dtype, array.tobytes())
				""", new ScriptContext(null, Map.of("converter", new Converter())));

		assertEquals(List.of("-119", "signed", "int8 b'\\x89PNG'"), output);
	}

	@Test
	void numpyArrayOfJavaArrayIsCopy() throws Exception {
		execute("""
				converter = script_context.params()['converter']
				array = converter.toNdArray(converter.getNumbers())
				array[0] = 9
				print(array.dtype, converter.getNumbers()[0])
				""", new ScriptContext(null, Map.of("converter", new Converter())));

		assertEquals(List.of("float64 1.5"), output);
	}

	@Test
	void recordIsCreatedByItsConstructor() throws Exception {
		AtomicReference<Object> created = new AtomicReference<>();

		execute("""
				from com.ugcs.geohammer.api.domain import ScriptParameter, ScriptSchema

				window = ScriptParameter("window", "Window", None, "INTEGER", True, "5", None, 1.0, None, None, None)
				schema = ScriptSchema("mark_peaks", "Mark peaks", None, ["csv"], None, [window], True)
				script_context.params()['created'].set(schema)
				""", new ScriptContext(null, Map.of("created", created)));

		assertEquals(new ScriptSchema("mark_peaks", "Mark peaks", null, List.of("csv"), null, List.of(
				new ScriptParameter("window", "Window", null, "INTEGER", true, "5", null, 1.0, null, null, null)),
				true), created.get());
	}

	@Test
	void globalsOfRunAreNotKeptForNextRun() throws Exception {
		execute("kept = 1", createContext());
		execute("print('kept' in globals())", createContext());

		assertEquals(List.of("False"), output);
	}

	@Test
	void javaExceptionIsRaisedAsMatchingPythonException() throws Exception {
		execute("""
				params = script_context.params()
				for name in ['argument', 'index', 'io', 'state']:
				    try:
				        params['caller'].call(params[name])
				    except Exception as e:
				        print(name, type(e).__name__, e)
				""", new ScriptContext(null, Map.of(
				"caller", new Caller(),
				"argument", createFailingTask(new IllegalArgumentException("bad")),
				"index", createFailingTask(new IndexOutOfBoundsException("bad")),
				"io", createFailingTask(new IOException("bad")),
				"state", createFailingTask(new IllegalStateException("bad")))));

		assertEquals(List.of(
				"argument ValueError java.lang.IllegalArgumentException: bad",
				"index IndexError java.lang.IndexOutOfBoundsException: bad",
				"io OSError java.io.IOException: bad",
				"state RuntimeError java.lang.IllegalStateException: bad"), output);
	}

	@Test
	void exceptionFailsRunWithPythonMessage() {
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

	@Test
	void scriptsRunAtTheSameTime() throws Exception {
		Path flag = scriptsDirectory.resolve("flag");
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread running = startExecution("""
				import os, time
				print('started')
				while not os.path.exists(r'%s'):
				    time.sleep(0.01)
				print('done')
				""".formatted(flag), failure);
		waitForOutput("started");
		List<String> next = new CopyOnWriteArrayList<>();

		interpreter.execute("print('second')", createContext(), next::add);

		assertEquals(List.of("second"), next);
		assertEquals(List.of("started"), output);
		Files.createFile(flag);
		running.join();
		assertNull(failure.get());
		assertEquals(List.of("started", "done"), output);
	}

	@Test
	void threadOutputDoesNotReachAnotherScript() throws Exception {
		Path flag = scriptsDirectory.resolve("flag");
		Path printed = scriptsDirectory.resolve("printed");
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread running = startExecution("""
				import os, threading, time
				def work():
				    while not os.path.exists(r'%s'):
				        time.sleep(0.01)
				    print('from thread')
				    open(r'%s', 'w').close()
				thread = threading.Thread(target=work)
				thread.start()
				print('started')
				thread.join()
				""".formatted(flag, printed), failure);
		waitForOutput("started");
		List<String> next = new CopyOnWriteArrayList<>();

		interpreter.execute("""
				import os, time
				open(r'%s', 'w').close()
				while not os.path.exists(r'%s'):
				    time.sleep(0.01)
				print('second')
				""".formatted(flag, printed), createContext(), next::add);
		running.join();

		assertNull(failure.get());
		assertEquals(List.of("second"), next);
		assertEquals(List.of("started"), output);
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
		return new ScriptContext(null, Map.of());
	}

	private static Callable<Object> createFailingTask(Exception failure) {
		return () -> {
			throw failure;
		};
	}

	private void execute(String code, ScriptContext context) throws Exception {
		interpreter.execute(code, context, output::add);
	}

	private Thread startExecution(String code, AtomicReference<Throwable> failure) {
		ScriptContext context = createContext();
		return Thread.ofPlatform().start(() -> {
			try {
				interpreter.execute(code, context, output::add);
			} catch (Exception e) {
				failure.set(e);
			}
		});
	}

	private void waitForOutput(String line) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(OUTPUT_TIMEOUT_SECONDS);
		while (!output.contains(line)) {
			assertTrue(System.nanoTime() < deadline, "no output: " + line);
			Thread.sleep(10);
		}
	}

	public static class Caller {

		public <V> V call(Callable<V> task) throws Exception {
			return task.call();
		}
	}

	public static class Converter {

		private final double[] numbers = {1.5, 2.5};

		public String getTypes(List<Object> items) {
			List<String> types = new ArrayList<>(items.size());
			for (Object item : items) {
				types.add(item != null ? item.getClass().getSimpleName() : "null");
			}
			return String.join(", ", types);
		}

		public String getValue(Map<String, String> values, String key) {
			return values.get(key);
		}

		public List<String> getNames() {
			return List.of("a", "b");
		}

		public Map<String, String> getValues() {
			return Map.of("window", "5");
		}

		public byte[] getBytes() {
			return new byte[] {(byte) 0x89, 'P', 'N', 'G'};
		}

		public double[] getNumbers() {
			return numbers;
		}

		public NDArray<Object> toNdArray(Object data) {
			return new NDArray<>(data, Array.getLength(data));
		}
	}
}
