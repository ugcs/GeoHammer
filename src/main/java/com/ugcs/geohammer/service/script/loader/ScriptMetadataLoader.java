package com.ugcs.geohammer.service.script.loader;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.util.Check;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public class ScriptMetadataLoader {

	private static final Logger log = LoggerFactory.getLogger(ScriptMetadataLoader.class);

	private final ScriptPaths scriptPaths;

	private final ObjectMapper objectMapper = new ObjectMapper();

	public ScriptMetadataLoader(ScriptPaths scriptPaths) {
		this.scriptPaths = Check.notNull(scriptPaths);
	}

	public List<ScriptMetadata> loadScriptMetadata() throws IOException {
		Path scriptsPath = scriptPaths.getScriptsPath();
		Path userScriptsPath = scriptPaths.getUserScriptsPath();
		List<ScriptMetadata> scripts = Files.isDirectory(scriptsPath)
				? loadScriptMetadataByPath(scriptsPath)
				: new ArrayList<>();
		if (!Files.isDirectory(userScriptsPath)) {
			return scripts;
		}
		for (ScriptMetadata userScript : loadScriptMetadataByPath(userScriptsPath)) {
			int index = indexOf(scripts, userScript.filename());
			if (index >= 0) {
				scripts.set(index, userScript);
			} else {
				scripts.add(userScript);
			}
		}
		return scripts;
	}

	private List<ScriptMetadata> loadScriptMetadataByPath(Path folder) throws IOException {
		List<ScriptMetadata> scripts = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, "*.json")) {
			for (Path metaFile : stream) {
				try {
					ScriptMetadata script =
							objectMapper.readValue(metaFile.toFile(), ScriptMetadata.class);
					scripts.add(script);
				} catch (IOException e) {
					log.warn("Skipped unreadable script description {}", metaFile.getFileName(), e);
				}
			}
		}
		return scripts;
	}

	private static int indexOf(List<ScriptMetadata> scripts, String filename) {
		for (int i = 0; i < scripts.size(); i++) {
			if (Objects.equals(scripts.get(i).filename(), filename)) {
				return i;
			}
		}
		return -1;
	}
}
