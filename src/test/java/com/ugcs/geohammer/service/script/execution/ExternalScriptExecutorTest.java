package com.ugcs.geohammer.service.script.execution;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.analytics.Event;
import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.service.script.env.PythonEnvironment;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.source.TemporaryCopyService;
import com.ugcs.geohammer.util.CommandExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExternalScriptExecutorTest {

	private static final Path SCRIPTS = Path.of("scripts");

	private static final String DESCRIPTION = """
			{"filename": "probe.py", "display_name": "Probe", "templates": ["csv"],
			 "parameters": [{"name": "line", "display_name": "Line", "type": "LINE_INDEX"}]}
			""";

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

	private PythonEnvironment pythonEnvironment;

	private ExternalScriptExecutor scriptExecutor;

	@BeforeEach
	void setUp() throws Exception {
		pythonEnvironment = new PythonEnvironment(ScriptTestSupport.IGNORED_STATUS);
		ScriptTestSupport.prepareOrSkip(pythonEnvironment);
		ScriptPaths scriptPaths = new ScriptPaths(directory.resolve("user"), SCRIPTS.toAbsolutePath());
		scriptExecutor = new ExternalScriptExecutor(new CommandExecutor(executor), pythonEnvironment, scriptPaths,
				new TemporaryCopyService(null), null, new IgnoredEvents(), new EventsFactory());
	}

	@AfterEach
	void tearDown() {
		executor.close();
	}

	@Test
	void runsOnBundledPythonWithShippedHelpers() throws Exception {
		Path script = directory.resolve("probe.py");
		Files.writeString(script, SCRIPT);
		ScriptMetadata metadata = new ObjectMapper().readValue(DESCRIPTION, ScriptMetadata.class);
		Path log = directory.resolve("log.nmea");
		Files.write(log, SENTENCES);
		NmeaFile file = new NmeaFile();
		file.open(log.toFile());

		List<String> lines = new CopyOnWriteArrayList<>();
		scriptExecutor.execute(file, script.toFile(), metadata, Map.of("line", "0"), lines::add);

		assertEquals(pythonEnvironment.getHome().toRealPath(), Path.of(findLine(lines, "prefix=")).toRealPath());
		assertEquals(SCRIPTS.resolve("script_utils.py").toRealPath(),
				Path.of(findLine(lines, "helpers=")).toRealPath());
	}

	private static String findLine(List<String> lines, String prefix) {
		for (String line : lines) {
			if (line.startsWith(prefix)) {
				return line.substring(prefix.length());
			}
		}
		throw new AssertionError("No output line starts with " + prefix + ": " + lines);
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
