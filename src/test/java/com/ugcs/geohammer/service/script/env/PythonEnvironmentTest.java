package com.ugcs.geohammer.service.script.env;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.ugcs.geohammer.service.script.execution.ScriptTestSupport;
import com.ugcs.geohammer.view.status.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PythonEnvironmentTest {

	private static final PythonEnvironment.Os CURRENT_OS = PythonEnvironment.Os.current();

	private static final String PLATFORM = CURRENT_OS.name().toLowerCase(Locale.ROOT) + "-aarch64";

	private static final String PYTHON_ENTRY = switch (CURRENT_OS) {
		case MACOS, LINUX -> "bin/python3.14";
		case WINDOWS -> "python.exe";
	};

	private static final String JEP_ENTRY = switch (CURRENT_OS) {
		case MACOS -> "lib/python3.14/site-packages/jep/libjep.jnilib";
		case LINUX -> "lib/python3.14/site-packages/jep/libjep.so";
		case WINDOWS -> "Lib/site-packages/jep/jep.dll";
	};

	private final Status status = ScriptTestSupport.IGNORED_STATUS;

	@TempDir
	private Path directory;

	@Test
	void firstPrepareUnpacksArchive() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", JEP_ENTRY, "jep"));
		PythonEnvironment python = createPython();

		python.prepare();

		assertEquals("python", Files.readString(python.getPath()));
		assertTrue(Files.isRegularFile(python.getJepLibrary()));
		assertTrue(Files.isRegularFile(python.getHome().resolve(".archive-sha256")));
	}

	@Test
	void preparedArchiveIsNotUnpackedAgain() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", JEP_ENTRY, "jep"));
		createPython().prepare();
		Path marker = createPython().getHome().resolve("marker");
		Files.writeString(marker, "kept");

		createPython().prepare();

		assertTrue(Files.exists(marker));
	}

	@Test
	void changedArchiveReplacesHomeAndKeepsPackages() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", JEP_ENTRY, "jep", "old.txt", "old"));
		PythonEnvironment python = createPython();
		python.prepare();
		Path installedPackage = python.getUserSitePackages().resolve("scipy").resolve("__init__.py");
		Files.createDirectories(installedPackage.getParent());
		Files.writeString(installedPackage, "");
		writeArchive(Map.of(PYTHON_ENTRY, "python 2", JEP_ENTRY, "jep"));

		createPython().prepare();

		assertEquals("python 2", Files.readString(python.getPath()));
		assertFalse(Files.exists(python.getHome().resolve("old.txt")));
		assertTrue(Files.exists(installedPackage));
	}

	@Test
	void interruptedUnpackingIsReplaced() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", JEP_ENTRY, "jep"));
		PythonEnvironment python = createPython();
		Files.createDirectories(python.getHome());
		Files.writeString(python.getHome().resolve("partial.txt"), "");

		python.prepare();

		assertFalse(Files.exists(python.getHome().resolve("partial.txt")));
		assertTrue(Files.isRegularFile(python.getPath()));
	}

	@Test
	void entryOutsideFolderIsRejected() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", "../escaped.txt", "escaped"));
		PythonEnvironment python = createPython();

		assertThrows(IOException.class, python::prepare);

		assertFalse(Files.exists(directory.resolve("user").resolve(PLATFORM).resolve("escaped.txt")));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void binFilesAreExecutable() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python", JEP_ENTRY, "jep"));
		PythonEnvironment python = createPython();

		python.prepare();

		assertTrue(Files.isExecutable(python.getPath()));
	}

	@Test
	void archiveWithoutJepFails() throws IOException {
		writeArchive(Map.of(PYTHON_ENTRY, "python"));
		PythonEnvironment python = createPython();

		IllegalStateException e = assertThrows(IllegalStateException.class, python::prepare);

		assertTrue(e.getMessage().contains(python.getHome().toString()), e.getMessage());
	}

	@Test
	void missingArchiveFailsNamingIt() {
		PythonEnvironment python = createPython();

		FileNotFoundException e = assertThrows(FileNotFoundException.class, python::prepare);

		assertTrue(e.getMessage().contains(PLATFORM + ".zip"));
	}

	private PythonEnvironment createPython() {
		return new PythonEnvironment(new FileSystemResource(getArchive()), directory.resolve("user"), CURRENT_OS,
				"aarch64", status);
	}

	private Path getArchive() {
		return directory.resolve("app").resolve(PLATFORM + ".zip");
	}

	private void writeArchive(Map<String, String> entries) throws IOException {
		Path archive = getArchive();
		Files.createDirectories(archive.getParent());
		try (OutputStream out = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Map.Entry<String, String> entry : entries.entrySet()) {
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
	}
}
