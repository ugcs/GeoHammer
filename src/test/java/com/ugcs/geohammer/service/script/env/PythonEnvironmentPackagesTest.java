package com.ugcs.geohammer.service.script.env;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.ugcs.geohammer.service.script.execution.ScriptTestSupport;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutionException;
import com.ugcs.geohammer.util.CommandExecutor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// unpacks the archive and installs packages into a temporary user folder; installing numpy needs network
class PythonEnvironmentPackagesTest {

	private static final Path PYTHON = Path.of("assembly/python");

	private static final Path SCRIPTS = Path.of("scripts");

	private static final ScriptMetadata METADATA = new ScriptMetadata("probe.py", "Probe", null, List.of(), List.of(),
			null, false, false);

	@TempDir
	Path directory;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private PythonEnvironment pythonEnvironment;

	private CommandExecutor commandExecutor;

	@BeforeEach
	void setUp() throws Exception {
		pythonEnvironment = new PythonEnvironment(PYTHON.toAbsolutePath(), directory.resolve("user"),
				ScriptTestSupport.IGNORED_STATUS);
		ScriptTestSupport.prepareOrSkip(pythonEnvironment);
		commandExecutor = new CommandExecutor(executor);
	}

	@AfterEach
	void tearDown() {
		executor.close();
	}

	@Test
	void unsupportedOperatingSystemIsRejected() throws Exception {
		File script = writeScript("os_script", "import os\n", "");
		ScriptMetadata metadata = new ScriptMetadata("os_script.py", "OS script", null, List.of(), List.of(),
				List.of("none"), false, false);

		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> createDependencies(pythonEnvironment).prepare(metadata, script));

		assertTrue(e.getMessage().contains("not supported"), e.getMessage());
	}

	@Test
	void unsupportedNumpyIsRejected() throws Exception {
		File script = writeScript("numpy_script", "import numpy\n", "numpy==1.26.0");

		assertThrows(CommandExecutionException.class,
				() -> createDependencies(pythonEnvironment).prepare(METADATA, script));

		assertFalse(Files.exists(pythonEnvironment.getUserSitePackages().resolve("numpy")));
	}

	@Test
	void importCheckSeesUserSite() throws Exception {
		Files.createDirectories(pythonEnvironment.getUserSitePackages());
		Files.writeString(pythonEnvironment.getUserSitePackages().resolve("geohammer_probe.py"), "");
		File script = writeScript("probe", "import geohammer_probe\n", "");

		createDependencies(pythonEnvironment).prepare(METADATA, script);

		PythonEnvironment otherUser = new PythonEnvironment(PYTHON.toAbsolutePath(), directory.resolve("other"),
				ScriptTestSupport.IGNORED_STATUS);
		otherUser.prepare();
		assertThrows(DependencyImportException.class,
				() -> createDependencies(otherUser).prepare(METADATA, script));
	}

	@Test
	void brokenPackageIsReinstalledWithoutQuestion() throws Exception {
		File script = writeScript("six_script", "import six\n", "six");
		ScriptDependencies dependencies = createDependencies(pythonEnvironment);
		dependencies.prepare(METADATA, script);
		Path module = pythonEnvironment.getUserSitePackages().resolve("six.py");
		Files.delete(module);

		dependencies.prepare(METADATA, script);

		assertTrue(Files.isRegularFile(module));
	}

	@Test
	void wrongRequirementsFailNamingModuleAndFile() throws Exception {
		File script = writeScript("absent_script", "import geohammer_absent_module\n", "six");

		DependencyImportException e = assertThrows(DependencyImportException.class,
				() -> createDependencies(pythonEnvironment).prepare(METADATA, script));

		assertTrue(e.getMessage().contains("geohammer_absent_module"), e.getMessage());
		assertTrue(e.getMessage().contains("absent_script_requirements.txt"), e.getMessage());
	}

	@Test
	void concurrentInstallsDoNotOverlap() throws Exception {
		OverlapCountingExecutor countingExecutor = new OverlapCountingExecutor(executor);
		ScriptDependencies dependencies = new ScriptDependencies(countingExecutor, pythonEnvironment,
				createScriptPaths(), ScriptTestSupport.IGNORED_STATUS);
		File first = writeScript("first", "import os\n", "");
		File second = writeScript("second", "import sys\n", "");
		CountDownLatch start = new CountDownLatch(1);

		Future<?> firstRun = executor.submit(() -> {
			start.await();
			dependencies.prepare(METADATA, first);
			return null;
		});
		Future<?> secondRun = executor.submit(() -> {
			start.await();
			dependencies.prepare(METADATA, second);
			return null;
		});
		start.countDown();
		firstRun.get();
		secondRun.get();

		assertEquals(1, countingExecutor.maxRunning.get());
	}

	@Test
	void generatedRequirementsSkipLocalModules() throws Exception {
		Path scripts = Files.createDirectory(directory.resolve("generated"));
		Path script = scripts.resolve("main.py");
		Files.writeString(script, "import requests\nimport helpers\nimport yaml\n");
		Files.writeString(scripts.resolve("helpers.py"), "import scipy\n");
		Files.writeString(scripts.resolve("yaml.py"), "");
		commandExecutor.execute(pythonEnvironment.createCommand(
				List.of("-m", "pip", "install", "--user", RequirementsGenerator.ANALYZER_PACKAGE)), null);

		Path requirements = new RequirementsGenerator(commandExecutor, pythonEnvironment,
				ScriptTestSupport.IGNORED_STATUS).generate(script.toFile());

		assertEquals(List.of("requests"), Files.readAllLines(requirements));
	}

	private File writeScript(String name, String code, String requirements) throws Exception {
		Path script = directory.resolve(name + ".py");
		Files.writeString(script, code);
		Files.writeString(directory.resolve(name + "_requirements.txt"), requirements + "\n");
		return script.toFile();
	}

	private ScriptPaths createScriptPaths() {
		return new ScriptPaths(directory.resolve("scripts"), SCRIPTS.toAbsolutePath());
	}

	private ScriptDependencies createDependencies(PythonEnvironment python) {
		return new ScriptDependencies(commandExecutor, python, createScriptPaths(), ScriptTestSupport.IGNORED_STATUS);
	}

	private static final class OverlapCountingExecutor extends CommandExecutor {

		private static final long HOLD_MILLIS = 200;

		private final AtomicInteger running = new AtomicInteger();

		private final AtomicInteger maxRunning = new AtomicInteger();

		OverlapCountingExecutor(ExecutorService executor) {
			super(executor);
		}

		@Override
		public void execute(Command command, @Nullable Consumer<String> onOutput)
				throws IOException, InterruptedException {
			maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
			try {
				Thread.sleep(HOLD_MILLIS);
				super.execute(command, onOutput);
			} finally {
				running.decrementAndGet();
			}
		}
	}
}
