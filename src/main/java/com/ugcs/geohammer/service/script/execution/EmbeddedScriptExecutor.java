package com.ugcs.geohammer.service.script.execution;

import java.util.Map;
import java.util.function.Consumer;

import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.util.Check;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class EmbeddedScriptExecutor implements ScriptExecutor {

	private final JepInterpreter jepInterpreter;

	// resolved on use: the API itself depends on the script runner
	private final ObjectProvider<Api> apiProvider;

	public EmbeddedScriptExecutor(JepInterpreter jepInterpreter, ObjectProvider<Api> apiProvider) {
		this.jepInterpreter = jepInterpreter;
		this.apiProvider = apiProvider;
	}

	@Override
	public void execute(String script, Map<String, Object> parameters, Consumer<String> onOutput)
			throws InterruptedException {
		Check.notNull(script);
		Check.notNull(parameters);

		jepInterpreter.execute(script, new ScriptContext(apiProvider.getObject(), parameters), onOutput);
	}
}
