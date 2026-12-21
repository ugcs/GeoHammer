package com.ugcs.geohammer.service.script.source;

import com.ugcs.geohammer.util.Check;

public record RawSource(String path) implements ScriptSource {

	public RawSource {
		Check.notEmpty(path);
	}
}
