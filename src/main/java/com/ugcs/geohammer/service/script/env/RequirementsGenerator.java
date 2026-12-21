package com.ugcs.geohammer.service.script.env;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutor;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.view.status.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.FileSystemUtils;

class RequirementsGenerator {

	static final String ANALYZER_PACKAGE = "pipreqs";

	private static final Logger log = LoggerFactory.getLogger(RequirementsGenerator.class);

	private static final String FILE_SUFFIX = "_requirements.txt";

	private final CommandExecutor commandExecutor;

	private final PythonEnvironment pythonEnvironment;

	private final Status status;

	RequirementsGenerator(CommandExecutor commandExecutor, PythonEnvironment pythonEnvironment, Status status) {
		this.commandExecutor = commandExecutor;
		this.pythonEnvironment = pythonEnvironment;
		this.status = status;
	}

	Path getRequirementsFile(File scriptFile) {
		String filenameWithoutExtension = FileNames.removeExtension(scriptFile.getName());
		return scriptFile.toPath().resolveSibling(filenameWithoutExtension + FILE_SUFFIX);
	}

	Path generate(File scriptFile) throws IOException, InterruptedException {
		String filename = scriptFile.getName();
		// the analyzer reads a whole folder, so it gets a folder with only this script
		Path tempDirectory = Files.createTempDirectory(FileNames.removeExtension(filename));
		try {
			Files.copy(scriptFile.toPath(), tempDirectory.resolve(filename));
			// the analyzer takes the names of the folder's modules as local imports;
			// the modules are empty, so their own imports are not collected
			addEmptyModules(scriptFile.toPath().getParent(), tempDirectory);
			Path analyzerOutput = tempDirectory.resolve("requirements.txt");
			Command command = pythonEnvironment.createCommand(List.of(
					"-m", "pipreqs.pipreqs", tempDirectory.toString(),
					"--encoding", "utf-8",
					"--mode", "no-pin",
					"--savepath", analyzerOutput.toString()));
			commandExecutor.execute(command, line -> status.showMessage(line, filename));

			Path requirementsFile = getRequirementsFile(scriptFile);
			Files.copy(analyzerOutput, requirementsFile, StandardCopyOption.REPLACE_EXISTING);
			return requirementsFile;
		} finally {
			deleteTempDirectory(tempDirectory);
		}
	}

	private static void addEmptyModules(Path scriptDirectory, Path tempDirectory) throws IOException {
		try (DirectoryStream<Path> modules = Files.newDirectoryStream(scriptDirectory, "*.py")) {
			for (Path module : modules) {
				Path target = tempDirectory.resolve(module.getFileName().toString());
				if (!Files.exists(target)) {
					Files.createFile(target);
				}
			}
		}
	}

	private static void deleteTempDirectory(Path directory) {
		try {
			FileSystemUtils.deleteRecursively(directory);
		} catch (IOException e) {
			log.warn("Cannot delete temporary folder {}", directory, e);
		}
	}
}
