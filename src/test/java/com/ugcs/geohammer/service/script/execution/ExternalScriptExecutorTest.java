package com.ugcs.geohammer.service.script.execution;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.ugcs.geohammer.Loader;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.model.FileManager;
import com.ugcs.geohammer.model.TestFileManagers;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.util.CommandExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ExternalScriptExecutorTest {

	private static final Path SCRIPTS = Path.of("scripts");

	private static final List<String> SENTENCES = List.of(
			"$GPRMC,120000.00,A,5657.0000,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120000.00,5657.0000,N,02406.0000,E,1,08,0.9,12.5,M,20.0,M,,",
			"$GPRMC,120001.00,A,5657.0010,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120001.00,5657.0010,N,02406.0000,E,2,08,0.9,12.5,M,20.0,M,,");

	private static final String SCRIPT = """
			import sys
			import script_utils
			print("prefix=" + sys.prefix)
			print("helpers=" + script_utils.__file__)
			""";

	@TempDir
	Path directory;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final FileManager fileManager = TestFileManagers.create();

	private PythonEnvironment pythonEnvironment;

	private ExternalScriptExecutor scriptExecutor;

	@BeforeEach
	void setUp() throws Exception {
		pythonEnvironment = new PythonEnvironment(ScriptTestSupport.IGNORED_STATUS);
		ScriptTestSupport.prepareOrSkip(pythonEnvironment);
		ScriptPaths scriptPaths = new ScriptPaths(directory.resolve("user"), SCRIPTS.toAbsolutePath());
		scriptExecutor = new ExternalScriptExecutor(new CommandExecutor(executor), pythonEnvironment, scriptPaths,
				mock(Loader.class), null, fileManager, null);
	}

	@AfterEach
	void tearDown() {
		executor.close();
	}

	@Test
	void runsOnBundledPythonWithShippedHelpers() throws Exception {
		List<String> lines = new CopyOnWriteArrayList<>();
		scriptExecutor.execute(SCRIPT, createParameters(), lines::add);

		assertEquals(pythonEnvironment.getHome().toRealPath(), Path.of(findLine(lines, "prefix=")).toRealPath());
		assertEquals(SCRIPTS.resolve("script_utils.py").toRealPath(),
				Path.of(findLine(lines, "helpers=")).toRealPath());
	}

	@Test
	void importsModuleOfUserScriptsFolder() throws Exception {
		Path userScripts = directory.resolve("user");
		Files.writeString(userScripts.resolve("helpers.py"), "NAME = 'local'\n");

		List<String> lines = new CopyOnWriteArrayList<>();
		scriptExecutor.execute("import helpers\nprint('module=' + helpers.NAME)\n",
				createParameters(), lines::add);

		assertEquals("local", findLine(lines, "module="));
	}

	@Test
	void codeGetsCopyOfWholeFileAndFlags() throws Exception {
		Map<String, Object> parameters = createParameters();
		parameters.put("window", 101);
		parameters.put("enabled", true);
		parameters.put("disabled", false);

		List<String> lines = new CopyOnWriteArrayList<>();
		scriptExecutor.execute("""
				import sys
				print("copy=" + sys.argv[1])
				print("sentences=" + str(len(open(sys.argv[1]).read().split())))
				print("args=" + " ".join(sorted(sys.argv[2:])))
				""", parameters, lines::add);

		String copy = findLine(lines, "copy=");
		assertTrue(copy.endsWith(".nmea"), copy);
		assertNotEquals(parameters.get(ScriptParameter.SOURCE_PATH), copy);
		assertFalse(Files.exists(Path.of(copy)));
		assertEquals("4", findLine(lines, "sentences="));
		assertEquals("--enabled --window 101", findLine(lines, "args="));
	}

	private Map<String, Object> createParameters() throws Exception {
		Path log = directory.resolve("log.nmea");
		Files.write(log, SENTENCES);
		NmeaFile file = new NmeaFile();
		file.open(log.toFile());
		fileManager.addFile(file);
		Map<String, Object> parameters = new HashMap<>();
		parameters.put(ScriptParameter.SOURCE_PATH, log.toString());
		return parameters;
	}

	private static String findLine(List<String> lines, String prefix) {
		for (String line : lines) {
			if (line.startsWith(prefix)) {
				return line.substring(prefix.length());
			}
		}
		throw new AssertionError("No output line starts with " + prefix + ": " + lines);
	}
}
