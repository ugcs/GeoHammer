package com.ugcs.geohammer.service.script.env;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.CommandExecutionException;
import com.ugcs.geohammer.util.CommandExecutor;
import com.ugcs.geohammer.view.status.Status;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

@Component
public class ScriptDependencies {

	private static final Logger log = LoggerFactory.getLogger(ScriptDependencies.class);

	// top-level modules that only the embedded interpreter provides: jep and the roots of Java packages
	private static final List<String> EMBEDDED_MODULES = List.of("jep", "java", "javax", "com", "org");

	private static final String MISSING_IMPORTS_PREFIX = "MISSING:";

	private final CommandExecutor commandExecutor;

	private final PythonEnvironment pythonEnvironment;

	private final RequirementsGenerator requirementsGenerator;

	private final ScriptPaths scriptPaths;

	private final Status status;

	// all scripts share one package folder: two installs into it at once leave broken packages
	private final ReentrantLock lock = new ReentrantLock();

	public ScriptDependencies(CommandExecutor commandExecutor, PythonEnvironment pythonEnvironment,
			ScriptPaths scriptPaths, Status status) {
		this.commandExecutor = commandExecutor;
		this.pythonEnvironment = pythonEnvironment;
		this.requirementsGenerator = new RequirementsGenerator(commandExecutor, pythonEnvironment, status);
		this.scriptPaths = scriptPaths;
		this.status = status;
	}

	public void prepare(ScriptMetadata metadata, File scriptFile)
			throws IOException, InterruptedException, DependencyImportException {
		Check.notNull(metadata);
		Check.notNull(scriptFile);

		if (!metadata.supportsCurrentOs()) {
			throw new IllegalStateException("Script '" + metadata.displayName()
					+ "' is not supported on this operating system.");
		}
		pythonEnvironment.prepare();
		install(scriptFile);
	}

	// requirements are written once for the code a script has: new code needs them written again
	public void removeRequirements(File scriptFile) throws IOException {
		Check.notNull(scriptFile);

		Files.deleteIfExists(requirementsGenerator.getRequirementsFile(scriptFile));
	}

	public void prepare(String code) throws IOException, InterruptedException, DependencyImportException {
		Check.notNull(code);

		pythonEnvironment.prepare();
		Path directory = Files.createTempDirectory("geohammer-script-");
		try {
			Path codeFile = directory.resolve("script_code.py");
			Files.writeString(codeFile, code);
			for (String module : EMBEDDED_MODULES) {
				Files.createFile(directory.resolve(module + ".py"));
			}
			install(codeFile.toFile());
		} finally {
			try {
				FileSystemUtils.deleteRecursively(directory);
			} catch (IOException e) {
				log.warn("Cannot delete temporary folder {}", directory, e);
			}
		}
	}

	private void install(File scriptFile)
			throws IOException, InterruptedException, DependencyImportException {
		lock.lockInterruptibly();
		try {
			String missingModule = findMissingModule(scriptFile);
			if (missingModule == null) {
				return;
			}
			Path requirementsFile = findOrGenerateRequirements(scriptFile);
			installPackages(scriptFile, List.of("-r", requirementsFile.toString()));
			missingModule = findMissingModule(scriptFile);
			if (missingModule != null) {
				status.showMessage("Module '" + missingModule + "' cannot be imported, reinstalling dependencies",
						scriptFile.getName());
				installPackages(scriptFile, List.of("--force-reinstall", "--no-cache-dir", "-r", requirementsFile.toString()));
				missingModule = findMissingModule(scriptFile);
				if (missingModule != null) {
					throw new DependencyImportException(missingModule, requirementsFile);
				}
			}
			status.showMessage("Dependencies installed for script " + scriptFile.getName(), scriptFile.getName());
		} finally {
			lock.unlock();
		}
	}

	private Path findOrGenerateRequirements(File scriptFile)
			throws IOException, InterruptedException {
		Path requirementsFile = requirementsGenerator.getRequirementsFile(scriptFile);
		if (Files.exists(requirementsFile)) {
			return requirementsFile;
		}
		installPackages(scriptFile, List.of(RequirementsGenerator.ANALYZER_PACKAGE));
		return requirementsGenerator.generate(scriptFile);
	}

	private void installPackages(File scriptFile, List<String> arguments)
			throws IOException, InterruptedException {
		List<String> args = new ArrayList<>(List.of("-m", "pip", "install", "--user",
				"-c", pythonEnvironment.getConstraintsFile().toString()));
		args.addAll(arguments);
		commandExecutor.execute(pythonEnvironment.createCommand(args),
				line -> status.showMessage(line, scriptFile.getName()));
	}

	private @Nullable String findMissingModule(File scriptFile) throws IOException, InterruptedException {
		Command command = pythonEnvironment.createCommand(List.of(
				scriptPaths.getCheckImportsScript().toString(), scriptFile.getAbsolutePath()));
		List<String> lines = new ArrayList<>();
		try {
			commandExecutor.execute(command, lines::add);
			return null;
		} catch (CommandExecutionException e) {
			for (String line : lines) {
				if (line.startsWith(MISSING_IMPORTS_PREFIX)) {
					return line.substring(MISSING_IMPORTS_PREFIX.length()).trim();
				}
			}
			throw new IllegalStateException("Cannot check the imports of " + scriptFile.getName() + ": "
					+ String.join(System.lineSeparator(), lines), e);
		}
	}
}
