package com.ugcs.geohammer.service.script.source;

import java.util.List;
import java.util.Map;

import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.util.Check;

public record ScriptContext(Api api, List<ScriptSource> sources, Map<String, Object> params) {

	public ScriptContext {
		Check.notEmpty(sources);
		Check.notNull(params);
	}
}
