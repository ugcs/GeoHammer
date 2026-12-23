package com.ugcs.geohammer.service.script;

import java.io.IOException;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.analytics.Event;
import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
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
import com.ugcs.geohammer.service.script.source.TemporaryCopyService;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScriptRunnerTest {

	private static final Path SCRIPTS = Path.of("scripts");

	private static final long RUN_TIMEOUT_SECONDS = 60;

	private static final long POLL_MILLIS = 50;

	private static final String STARTED_FLAG = "started";

	private static final String DESCRIPTION = """
			{"filename": "%s", "display_name": "Probe", "templates": ["csv"],
			 "parameters": [{"name": "line", "display_name": "Line", "type": "LINE_INDEX"}]}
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

	private final TaskService taskService = new TaskService(event -> {});

	private PythonEnvironment pythonEnvironment;

	private ScriptPaths scriptPaths;

	private ImportCheckCountingExecutor commandExecutor;

	private ScriptRunner runner;

	@BeforeEach
	void setUp() throws Exception {
		pythonEnvironment = new PythonEnvironment(ScriptTestSupport.IGNORED_STATUS);
		ScriptTestSupport.prepareOrSkip(pythonEnvironment);
		Files.createDirectories(directory.resolve("user"));
		scriptPaths = new ScriptPaths(directory.resolve("user"), SCRIPTS.toAbsolutePath());
		commandExecutor = new ImportCheckCountingExecutor(executor);
		runner = createRunner();
	}

	@AfterEach
	void tearDown() {
		executor.close();
	}

	@Test
	void dependenciesAreCheckedOncePerRun() throws Exception {
		ScriptMetadata metadata = writeScript("print_script.py", "import os\nprint('done')\n");
		List<SgyFile> files = List.of(openLog("a"), openLog("b"), openLog("c"));

		runner.submit(files, metadata, Map.of("line", "0"), output::add)
				.get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS);

		assertEquals(1, commandExecutor.importChecks.get());
		assertEquals(List.of("done", "done", "done"), output);
	}

	@Test
	void errorStopsRunWithOutputUpToIt() throws Exception {
		ScriptMetadata metadata = writeScript("failing_script.py",
				"import os, sys\nprint(os.path.basename(sys.argv[1]))\nsys.exit(1)\n");
		List<SgyFile> files = List.of(openLog("first"), openLog("second"));

		CompletableFuture<Void> future = runner.submit(files, metadata, Map.of("line", "0"), output::add);

		ExecutionException e = assertThrows(ExecutionException.class,
				() -> future.get(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS));
		assertInstanceOf(ScriptExecutionException.class, e.getCause());
		assertEquals(1, output.size());
		assertTrue(output.getFirst().startsWith("first"), output.getFirst());
		assertNull(runner.getRunningScript(files.get(1)));
	}

	@Test
	void cancelStopsRunBeforeResult() throws Exception {
		ScriptMetadata metadata = writeSleepScript();
		SgyFile file = openLog("a");

		CompletableFuture<Void> future = runner.submit(List.of(file), metadata, Map.of("line", "0"), output::add);
		awaitStart(future);
		assertSame(metadata, runner.getRunningScript(file));
		future.cancel(true);

		assertTrue(future.isCancelled());
		assertNull(runner.getRunningScript(file));
		awaitNoTasks();
	}

	@Test
	void cancelFromStatusBarStopsRun() throws Exception {
		ScriptMetadata metadata = writeSleepScript();
		SgyFile file = openLog("a");

		CompletableFuture<Void> future = runner.submit(List.of(file), metadata, Map.of("line", "0"), output::add);
		awaitStart(future);
		Task<?> task = taskService.getTasks().getFirst();
		taskService.cancelTask(task);

		assertTrue(future.isCancelled());
		assertNull(runner.getRunningScript(file));
		awaitNoTasks();
	}

	@Test
	void busyFileFailsWithoutTask() throws Exception {
		ScriptMetadata metadata = writeSleepScript();
		SgyFile file = openLog("a");
		CompletableFuture<Void> running = runner.submit(List.of(file), metadata, Map.of("line", "0"), output::add);
		awaitStart(running);

		CompletableFuture<Void> skipped = runner.submit(List.of(file), metadata, Map.of("line", "0"), output::add);

		ExecutionException e = assertThrows(ExecutionException.class, skipped::get);
		assertInstanceOf(ScriptExecutionException.class, e.getCause());
		assertEquals(1, taskService.getTasks().size());
		running.cancel(true);
		awaitNoTasks();
	}

	private ScriptRunner createRunner() {
		TemporaryCopyService temporaryCopyService = new TemporaryCopyService(null);
		EventsFactory eventsFactory = new EventsFactory();
		return new ScriptRunner(
				new ExternalScriptExecutor(commandExecutor, pythonEnvironment, scriptPaths, temporaryCopyService,
						null, new IgnoredEvents(), eventsFactory),
				new EmbeddedScriptExecutor(new JepInterpreter(pythonEnvironment), null, temporaryCopyService,
						new IgnoredEvents(), eventsFactory),
				new ScriptDependencies(commandExecutor, pythonEnvironment, scriptPaths, ScriptTestSupport.IGNORED_STATUS),
				scriptPaths, null, taskService, executor);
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

	private static final class ImportCheckCountingExecutor extends CommandExecutor {

		private final AtomicInteger importChecks = new AtomicInteger();

		ImportCheckCountingExecutor(ExecutorService executor) {
			super(executor);
		}

		@Override
		public void execute(Command command, @Nullable Consumer<String> onOutput)
				throws IOException, InterruptedException {
			if (String.join(" ", command.args()).contains("check_imports.py")) {
				importChecks.incrementAndGet();
			}
			super.execute(command, onOutput);
		}
	}
}
