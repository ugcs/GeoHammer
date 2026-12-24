package com.ugcs.geohammer.service.script.source;

import java.util.Map;

import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.util.Check;

public record ScriptContext(Api api, Map<String, Object> params) {

	public ScriptContext {
		Check.notNull(params);
	}
}
