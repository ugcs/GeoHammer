package com.ugcs.geohammer.service.script.env;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Command;
import com.ugcs.geohammer.util.OperatingSystemUtils;
import com.ugcs.geohammer.util.UserPaths;
import com.ugcs.geohammer.view.status.Status;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

@Component
public class PythonEnvironment {

	private static final Logger log = LoggerFactory.getLogger(PythonEnvironment.class);

	private static final String ARCHIVE_DIRECTORY = "python/";

	private static final String PYTHON_DIRECTORY = "python";

	private static final String RUNTIME_DIRECTORY = "runtime";

	private static final String CHECKSUM_FILE = ".archive-sha256";

	private static final String PYTHON_VERSION = "3.14";

	private final Resource archive;

	private final Path home;

	private final Path userBase;

	private final Os os;

	private final Status status;

	private final ReentrantLock prepareLock = new ReentrantLock();

	private boolean prepared;

	@Autowired
	public PythonEnvironment(Status status) {
		this(UserPaths.GEOHAMMER_PATH.resolve(PYTHON_DIRECTORY), status);
	}

	public PythonEnvironment(Path userPythonDirectory, Status status) {
		this(new ClassPathResource(ARCHIVE_DIRECTORY + getPlatform(Os.current(), currentArch()) + ".zip"),
				userPythonDirectory, Os.current(), currentArch(), status);
	}

	public PythonEnvironment(Resource archive, Path userPythonDirectory, Os os, String arch, Status status) {
		Check.notNull(archive);
		Check.notNull(userPythonDirectory);
		Check.notNull(os);
		Check.notEmpty(arch);
		Check.notNull(status);

		this.archive = archive;
		this.userBase = userPythonDirectory.resolve(getPlatform(os, arch));
		this.home = userBase.resolve(RUNTIME_DIRECTORY);
		this.os = os;
		this.status = status;
	}

	public Path getHome() {
		return home;
	}

	public Path getPath() {
		return os == Os.WINDOWS
				? home.resolve("python.exe")
				: home.resolve("bin").resolve("python" + PYTHON_VERSION);
	}

	public Path getJepLibrary() {
		Path jep = getSitePackages().resolve("jep");
		return switch (os) {
			case MACOS -> jep.resolve("libjep.jnilib");
			case LINUX -> jep.resolve("libjep.so");
			case WINDOWS -> jep.resolve("jep.dll");
		};
	}

	public Path getWindowsPythonLibrary() {
		return home.resolve("python" + PYTHON_VERSION.replace(".", "") + ".dll");
	}

	public Path getUserSitePackages() {
		return os == Os.WINDOWS
				? userBase.resolve("Python" + PYTHON_VERSION.replace(".", "")).resolve("site-packages")
				: userBase.resolve("lib").resolve("python" + PYTHON_VERSION).resolve("site-packages");
	}

	public Path getConstraintsFile() {
		return home.resolve("constraints.txt");
	}

	public Command createCommand(List<String> arguments) {
		List<String> args = new ArrayList<>(arguments.size() + 1);
		args.add(getPath().toString());
		args.addAll(arguments);
		return new Command(args, Map.of(
				"PYTHONUSERBASE", userBase.toString(),
				"PYTHONDONTWRITEBYTECODE", "1",
				"PYTHONHOME", home.toString(),
				"PYTHONPATH", ""));
	}

	public void prepare() throws IOException {
		prepareLock.lock();
		try {
			if (prepared) {
				return;
			}
			if (!archive.exists()) {
				throw new FileNotFoundException("Bundled Python archive not found: " + archive);
			}
			String checksum = computeChecksum(archive);
			if (!checksum.equals(readChecksum())) {
				status.showProgressText("Preparing bundled Python...");
				unpack(checksum);
			}
			if (!isAvailable()) {
				throw new IllegalStateException("Bundled Python not found in " + home);
			}
			prepared = true;
		} finally {
			prepareLock.unlock();
		}
	}

	private boolean isAvailable() {
		return Files.isRegularFile(getPath()) && Files.isRegularFile(getJepLibrary());
	}

	private Path getSitePackages() {
		return os == Os.WINDOWS
				? home.resolve("Lib").resolve("site-packages")
				: home.resolve("lib").resolve("python" + PYTHON_VERSION).resolve("site-packages");
	}

	private @Nullable String readChecksum() throws IOException {
		Path checksumFile = home.resolve(CHECKSUM_FILE);
		return Files.isRegularFile(checksumFile) ? Files.readString(checksumFile).strip() : null;
	}

	private void unpack(String checksum) throws IOException {
		log.info("Unpacking bundled Python from {} into {}", archive, home);
		// the checksum is written last, so an interrupted unpacking is repeated on the next run
		FileSystemUtils.deleteRecursively(home);
		Files.createDirectories(home);
		extract(home);
		if (os != Os.WINDOWS) {
			setExecutable(home.resolve("bin"));
		}
		Files.writeString(home.resolve(CHECKSUM_FILE), checksum);
	}

	private void extract(Path directory) throws IOException {
		Path root = directory.toAbsolutePath().normalize();
		try (ZipInputStream zip = new ZipInputStream(archive.getInputStream())) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				Path target = root.resolve(entry.getName()).normalize();
				if (!target.startsWith(root) || target.equals(root)) {
					throw new IOException("Bundled Python archive entry is outside the folder: " + entry.getName());
				}
				if (entry.isDirectory()) {
					Files.createDirectories(target);
					continue;
				}
				Files.createDirectories(target.getParent());
				Files.copy(zip, target);
			}
		}
	}

	private static void setExecutable(Path directory) throws IOException {
		if (!Files.isDirectory(directory)) {
			return;
		}
		try (DirectoryStream<Path> paths = Files.newDirectoryStream(directory)) {
			for (Path path : paths) {
				if (Files.isRegularFile(path)) {
					Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwxr-xr-x"));
				}
			}
		}
	}

	private static String computeChecksum(Resource resource) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		try (InputStream in = new DigestInputStream(resource.getInputStream(), digest)) {
			in.transferTo(OutputStream.nullOutputStream());
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	private static String getPlatform(Os os, String arch) {
		return os.folderName + "-" + arch;
	}

	private static String currentArch() {
		return switch (System.getProperty("os.arch").toLowerCase(Locale.ROOT)) {
			case "aarch64", "arm64" -> "aarch64";
			case "amd64", "x86_64", "x64" -> "x86_64";
			default -> System.getProperty("os.arch");
		};
	}

	public enum Os {
		MACOS("macos"),
		LINUX("linux"),
		WINDOWS("windows");

		private final String folderName;

		Os(String folderName) {
			this.folderName = folderName;
		}

		public static Os current() {
			if (OperatingSystemUtils.isWindows()) {
				return WINDOWS;
			}
			return OperatingSystemUtils.isMac() ? MACOS : LINUX;
		}
	}
}
