package com.ugcs.geohammer.service.script.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.OperatingSystemUtils;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Templates;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record ScriptMetadata(
        String filename,
        @JsonProperty("display_name")
        String displayName,
        @Nullable String description,
        List<ScriptParameter> parameters,
        List<String> templates,
        @JsonProperty("operating_systems")
        @Nullable List<String> operatingSystems,
        @JsonProperty("embedded")
        boolean embedded
) {
	public Map<String, Object> resolveParameters(SgyFile sgyFile, Map<String, Object> parameters) {
		Map<String, Object> resolved = new HashMap<>(parameters);
		for (ScriptParameter param : parameters()) {
			Object given = parameters.get(param.name());
			String value = param.resolveValue(sgyFile, given != null ? given.toString() : null);
			if (Strings.isNullOrEmpty(value)) {
				resolved.remove(param.name());
			} else {
				resolved.put(param.name(), param.type().parse(value));
			}
		}
		return resolved;
	}

	@Nullable
	private ScriptParameter findParameter(String name) {
		for (ScriptParameter param : parameters()) {
			if (param.name().equals(name)) {
				return param;
			}
		}
		return null;
	}

	public boolean appliesTo(@Nullable SgyFile file) {
		String fileTemplate = Templates.getTemplateName(file);
		if (fileTemplate == null) {
			return true;
		}
		for (String template : Nulls.toEmpty(templates)) {
			if (template.equalsIgnoreCase(fileTemplate) || (file instanceof CsvFile && template.equalsIgnoreCase("csv"))) {
				return true;
			}
		}
		return false;
	}

	public boolean supportsCurrentOs() {
		if (operatingSystems == null || operatingSystems.isEmpty()) {
			return true;
		}
		if (OperatingSystemUtils.isWindows()) {
			return operatingSystems.contains("win");
		}
		if (OperatingSystemUtils.isMac()) {
			return operatingSystems.contains("mac");
		}
		if (OperatingSystemUtils.isLinux()) {
			return operatingSystems.contains("linux");
		}
		return false;
	}

	public void validateParameters(Map<String, String> parameters) throws ScriptValidationException {
		List<String> missing = new ArrayList<>();
		try {
			for (ScriptParameter param : parameters()) {
				param.validate();
				String value = parameters.get(param.name());
				if (!Strings.isNullOrEmpty(value)) {
					param.validateValue(value);
				} else if (param.required() && param.isVisible() && !param.isDerivedFromFile()) {
					missing.add(param.displayName());
				}
			}
		} catch (IllegalArgumentException e) {
			throw new ScriptValidationException(e.getMessage());
		}
		if (!missing.isEmpty()) {
			throw new ScriptValidationException("Missing required parameters: " + String.join(", ", missing));
		}
	}

}
