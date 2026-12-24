package com.ugcs.geohammer.service.script.execution;

import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

public interface ScriptExecutor {

	void execute(String script, Map<String, Object> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException;
}
