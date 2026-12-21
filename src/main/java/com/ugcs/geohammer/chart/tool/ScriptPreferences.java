package com.ugcs.geohammer.chart.tool;

import java.util.Map;

import com.ugcs.geohammer.Settings;
import com.ugcs.geohammer.util.FileNames;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
public class ScriptPreferences {

	private static final String GROUP = "script_execution_tool";

	private static final String LAST_SELECTED_SCRIPT_PREFIX = "last_selected_script";

	private final Settings settings;

	public ScriptPreferences(Settings settings) {
		this.settings = settings;
	}

	public @Nullable String getLastSelectedScript(@Nullable String templateName) {
		return settings.getString(GROUP, LAST_SELECTED_SCRIPT_PREFIX + "_" + templateName);
	}

	public void setLastSelectedScript(String templateName, String scriptFilename) {
		settings.setValue(GROUP, LAST_SELECTED_SCRIPT_PREFIX + "_" + templateName, scriptFilename);
	}

	public String getParamValue(String scriptFilename, String paramName, String defaultValue) {
		return settings.getStringOrDefault(GROUP, paramKey(scriptFilename, paramName), defaultValue);
	}

	public void setParamValues(String scriptFilename, Map<String, String> params) {
		params.forEach((name, value) -> settings.setValue(GROUP, paramKey(scriptFilename, name), value));
	}

	private static String paramKey(String scriptFilename, String paramName) {
		return FileNames.removeExtension(scriptFilename) + "." + paramName;
	}
}
