package com.ugcs.geohammer.service.script.source;

import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.util.Check;

public record DataSource(String path, IndexRange rowRange) implements ScriptSource {

	public DataSource {
		Check.notEmpty(path);
		Check.notNull(rowRange);
	}
}
