package com.ugcs.geohammer.service.script;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.Loader;
import com.ugcs.geohammer.analytics.Event;
import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.model.FileManager;
import com.ugcs.geohammer.model.TestFileManagers;
import com.ugcs.geohammer.model.Task;
import com.ugcs.geohammer.service.TaskService;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.env.ScriptDependencies;
import com.ugcs.geohammer.service.script.execution.EmbeddedScriptExecutor;
import com.ugcs.geohammer.service.script.execution.ExternalScriptExecutor;
import com.ugcs.geohammer.service.script.execution.JepInterpreter;
import com.ugcs.geohammer.service.script.execution.ScriptTestSupport;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.util.CommandExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ScriptRunnerTest {

	private static final Path SCRIPTS = Path.of("scripts");

	private static final long RUN_TIMEOUT_SECONDS = 60;

	private static final long POLL_MILLIS = 50;

	private static final String STARTED_FLAG = "started";

	private static final String DESCRIPTION = """
			{"filename": "%s", "display_name": "Probe", "templates": ["csv"],
			 "parameters": [{"name": "line", "display_name": "Line", "type": "LINE_INDEX"},
			                {"name": "original-path", "type": "ORIGINAL_PATH"}]}
			""";

	private static final List<String> SENTENCES = List.of(
			"$GPRMC,120000.00,A,5657.0000,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120000.00,5657.0000,N,02406.0000,E,1,08,0.9,12.5,M,20.0,M,,",
			"$GPRMC,120001.00,A,5657.0010,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120001.00,5657.0010,N,02406.0000,E,2,08,0.9,12.5,M,20.0,M,,");

	@TempDir
	Path directory;

	private final List<String> output = new CopyOnWriteArrayList<>();

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final FileManager fileManager = TestFileManagers.create();

	private final TaskService taskService = new TaskService(event -> {});

	private PythonEnvironment pythonEnvironment;

	private ScriptPaths scriptPaths;

	private CommandExecutor commandExecutor;

	private ScriptRunner runner;

	@BeforeEach
	void setUp() throws Exception {
		pythonEnvironment = new PythonEnvironment(ScriptTestSupport.IGNORED_STATUS);
		ScriptTestSupport.prepareOrSkip(pythonEnvironment);
		Files.createDirectories(directory.resolve("user"));
		scriptPaths = new ScriptPaths(directory.resolve("user"), SCRIPTS.toAbsolutePath());
		commandExecutor = new CommandExecutor(executor);
		runner = createRunner();
	}

	@AfterEach
	void tearDown() {
		executor.close();
	}

	@Test
	void scriptGetsParametersResolvedForFile() throws Exception {
		ScriptMetadata metadata = writeScript("print_script.py", "import sys\nprint(' '.join(sys.argv[2:]))\n");
		SgyFile file = openLog("a");

		runner.submit(metadata, createParameters(file), output::add).get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS);

		String args = output.getFirst();
		assertTrue(args.contains("--line 0"), args);
		assertTrue(args.contains("--original-path " + file.getFile().getAbsolutePath()), args);
		assertFalse(args.contains(ScriptParameter.SOURCE_PATH), args);
	}

	@Test
	void closedFileFailsRun() throws Exception {
		ScriptMetadata metadata = writeScript("print_script.py", "print('done')\n");

		CompletableFuture<Void> future = runner.submit(metadata,
				Map.of("line", "0", ScriptParameter.SOURCE_PATH, "closed.nmea"), output::add);

		ExecutionException e = assertThrows(ExecutionException.class,
				() -> future.get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS));
		assertInstanceOf(ScriptExecutionException.class, e.getCause());
		assertTrue(output.isEmpty());
	}

	@Test
	void codeRunsInsideApp() throws Exception {
		runner.submit("import jep\nprint(len(script_context.params()))\n", Map.of(), output::add)
				.get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS);

		assertEquals(List.of("0"), output);
	}

	@Test
	void errorFailsRunWithOutputUpToIt() throws Exception {
		ScriptMetadata metadata = writeScript("failing_script.py",
				"import os, sys\nprint(os.path.basename(sys.argv[1]))\nsys.exit(1)\n");
		SgyFile file = openLog("first");

		CompletableFuture<Void> future = runner.submit(metadata, createParameters(file), output::add);

		ExecutionException e = assertThrows(ExecutionException.class,
				() -> future.get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS));
		assertInstanceOf(ScriptExecutionException.class, e.getCause());
		assertEquals(1, output.size());
		assertTrue(output.getFirst().startsWith("first"), output.getFirst());
	}

	@Test
	void cancelStopsRunBeforeResult() throws Exception {
		ScriptMetadata metadata = writeSleepScript();
		SgyFile file = openLog("a");

		CompletableFuture<Void> future = runner.submit(metadata, createParameters(file), output::add);
		awaitStart(future);
		future.cancel(true);

		assertTrue(future.isCancelled());
		awaitNoTasks();
	}

	@Test
	void cancelFromStatusBarStopsRun() throws Exception {
		ScriptMetadata metadata = writeSleepScript();
		SgyFile file = openLog("a");

		CompletableFuture<Void> future = runner.submit(metadata, createParameters(file), output::add);
		awaitStart(future);
		Task<?> task = taskService.getTasks().getFirst();
		taskService.cancelTask(task);

		assertTrue(future.isCancelled());
		awaitNoTasks();
	}

	private ScriptRunner createRunner() {
		JepInterpreter jepInterpreter = new JepInterpreter(pythonEnvironment);
		return new ScriptRunner(
				new ExternalScriptExecutor(commandExecutor, pythonEnvironment, scriptPaths,
						mock(Loader.class), null, fileManager, null),
				new EmbeddedScriptExecutor(jepInterpreter, mock(ObjectProvider.class)), jepInterpreter,
				new ScriptDependencies(commandExecutor, pythonEnvironment, scriptPaths, ScriptTestSupport.IGNORED_STATUS),
				scriptPaths, fileManager, taskService, executor, new IgnoredEvents(), new EventsFactory());
	}

	private static Map<String, Object> createParameters(SgyFile file) {
		Assertions.assertNotNull(file.getFile());
		return Map.of("line", "0", ScriptParameter.SOURCE_PATH, file.getFile().getAbsolutePath());
	}

	// a cancelled run ends when its script stops
	private void awaitNoTasks() throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(RUN_TIMEOUT_SECONDS / 2);
		while (!taskService.getTasks().isEmpty()) {
			assertTrue(System.nanoTime() < deadline, "the run did not stop");
			Thread.sleep(POLL_MILLIS);
		}
	}

	private void awaitStart(CompletableFuture<Void> future) throws InterruptedException {
		while (!Files.exists(directory.resolve(STARTED_FLAG))) {
			assertFalse(future.isDone(), "the script ended before it started sleeping");
			Thread.sleep(POLL_MILLIS);
		}
	}

	// the script creates a flag file before sleeping, so a test acts while it runs
	private ScriptMetadata writeSleepScript() throws Exception {
		Path flag = directory.resolve(STARTED_FLAG);
		return writeScript("sleep_script.py", "import pathlib, time\npathlib.Path(r'%s').touch()\ntime.sleep(60)\n"
				.formatted(flag));
	}

	private ScriptMetadata writeScript(String filename, String code) throws Exception {
		Path user = directory.resolve("user");
		Files.writeString(user.resolve(filename), code);
		Files.writeString(user.resolve(filename.replace(".py", "_requirements.txt")), "");
		return new ObjectMapper().readValue(DESCRIPTION.formatted(filename), ScriptMetadata.class);
	}

	private NmeaFile openLog(String name) throws Exception {
		Path log = directory.resolve(name + ".nmea");
		Files.write(log, SENTENCES);
		NmeaFile file = new NmeaFile();
		file.open(log.toFile());
		fileManager.addFile(file);
		return file;
	}

	private static final class IgnoredEvents implements EventSender {

		@Override
		public void send(Event event) {
		}

		@Override
		public void shutdown() {
		}
	}
}
