package com.ugcs.geohammer.service.script.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.OperatingSystemUtils;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Templates;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
        boolean embedded,
        @JsonProperty("stepwise_undo")
        boolean stepwiseUndo
) {
	public boolean hasLineParameter() {
		return findLineParameter() != null;
	}

	@Nullable
	public IndexRange getLineRange(SgyFile sgyFile, Map<String, String> parameters) throws ScriptValidationException {
		Integer lineIndex = getLineIndex(parameters);
		if (lineIndex == null) {
			return null;
		}
		IndexRange lineRange = sgyFile.getLineRanges().get(lineIndex);
		if (lineRange == null) {
			throw new ScriptValidationException("Line " + lineIndex + " not found in the selected file");
		}
		return lineRange;
	}

	public Map<String, String> resolveParameters(SgyFile sgyFile, Map<String, String> parameters) {
		Map<String, String> resolved = new LinkedHashMap<>();
		for (ScriptParameter param : parameters()) {
			String value = param.resolveValue(sgyFile, parameters.get(param.name()));
			if (value != null) {
				resolved.put(param.name(), value);
			}
		}
		for (Map.Entry<String, String> entry : parameters.entrySet()) {
			resolved.putIfAbsent(entry.getKey(), entry.getValue());
		}
		return resolved;
	}

	public Map<String, Object> parseParameters(Map<String, String> values) {
		Map<String, Object> parsed = HashMap.newHashMap(values.size());
		for (Map.Entry<String, String> entry : values.entrySet()) {
			String value = entry.getValue();
			if (Strings.isNullOrEmpty(value)) {
				continue;
			}
			ScriptParameter parameter = findParameter(entry.getKey());
			parsed.put(entry.getKey(), parameter != null ? parameter.type().parse(value) : value);
		}
		return Map.copyOf(parsed);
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

	@Nullable
	private ScriptParameter findLineParameter() {
		for (ScriptParameter param : parameters()) {
			if (param.type() == ScriptParameter.ParameterType.LINE_INDEX) {
				return param;
			}
		}
		return null;
	}

	@Nullable
	private Integer getLineIndex(Map<String, String> parameters) throws ScriptValidationException {
		ScriptParameter lineParameter = findLineParameter();
		if (lineParameter == null) {
			return null;
		}
		String value = parameters.get(lineParameter.name());
		if (value == null || value.isBlank()) {
			throw new ScriptValidationException(
					"Parameter '" + lineParameter.displayName() + "' is not set");
		}
		try {
			return Integer.valueOf(value.trim());
		} catch (NumberFormatException e) {
			throw new ScriptValidationException("Invalid line index: " + value);
		}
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

	public boolean isBooleanParameter(String name) {
		ScriptParameter param = findParameter(name);
		return param != null && param.type() == ScriptParameter.ParameterType.BOOLEAN;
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
