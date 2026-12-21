package com.ugcs.geohammer.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record Command(List<String> args, Map<String, String> variables) {

	public Command {
		Check.notEmpty(args);
		Check.notNull(variables);
	}

	public Command(List<String> args) {
		this(args, Map.of());
	}

	public Command withVariable(String name, String value) {
		Check.notEmpty(name);
		Check.notNull(value);

		Map<String, String> extended = new HashMap<>(variables);
		extended.put(name, value);
		return new Command(args, extended);
	}
}
