package com.ugcs.geohammer.service.script.source;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import com.ugcs.geohammer.Loader;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TemporaryCopyService {

	private static final Logger log = LoggerFactory.getLogger(TemporaryCopyService.class);

	private final Loader loader;

	public TemporaryCopyService(Loader loader) {
		this.loader = loader;
	}

	public File create(SgyFile sgyFile, @Nullable IndexRange lineRange) throws IOException {
		Check.notNull(sgyFile);

		File tempFile = createTempFile(sgyFile);
		try {
			copy(sgyFile, tempFile, lineRange);
		} catch (IOException | RuntimeException e) {
			delete(tempFile);
			throw e;
		}
		return tempFile;
	}

	public void loadBack(SgyFile sgyFile, File tempFile) throws IOException {
		Check.notNull(sgyFile);
		Check.notNull(tempFile);

		loader.loadFrom(sgyFile, tempFile);
	}

	public void delete(File tempFile) {
		if (!tempFile.delete()) {
			log.warn("Failed to delete temporary file: {}", tempFile);
		}
	}

	private File createTempFile(SgyFile sgyFile) throws IOException {
		File source = Check.notNull(sgyFile.getFile());
		String fileName = source.getName();
		String prefix = FileNames.removeExtension(fileName);
		String suffix = "." + FileNames.getExtension(fileName);
		return Files.createTempFile(prefix, suffix).toFile();
	}

	private void copy(SgyFile from, File to, @Nullable IndexRange lineRange) throws IOException {
		if (lineRange != null) {
			from.save(to, lineRange);
			return;
		}
		if (from instanceof TraceFile) {
			Files.copy(Check.notNull(from.getFile()).toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
			return;
		}
		from.save(to);
	}
}
