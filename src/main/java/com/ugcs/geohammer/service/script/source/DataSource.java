package com.ugcs.geohammer.service.script.source;

import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.util.Check;

public record DataSource(String path, ValueRange range) implements ScriptSource {

	public DataSource {
		Check.notEmpty(path);
		Check.notNull(range);
	}
}
