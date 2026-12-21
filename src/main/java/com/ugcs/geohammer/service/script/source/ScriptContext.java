package com.ugcs.geohammer.service.script.source;

import java.util.List;
import java.util.Map;

import com.ugcs.geohammer.api.GeoHammerApi;
import com.ugcs.geohammer.util.Check;

public record ScriptContext(GeoHammerApi api, List<ScriptSource> sources, Map<String, Object> params) {

	public ScriptContext {
		Check.notNull(api);
		Check.notEmpty(sources);
		Check.notNull(params);
	}
}
