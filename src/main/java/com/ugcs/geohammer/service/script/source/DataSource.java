package com.ugcs.geohammer.service.script.source;

import com.ugcs.geohammer.util.Check;

public record DataSource(String path) implements ScriptSource {

	public DataSource {
		Check.notEmpty(path);
	}
}
