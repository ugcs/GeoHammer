package com.ugcs.geohammer.util;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandTest {

	@Test
	void withVariableReplacesValueAndKeepsOriginal() {
		Command command = new Command(List.of("python"), Map.of("PYTHONPATH", "", "PYTHONHOME", "/home"));

		Command extended = command.withVariable("PYTHONPATH", "/scripts");

		assertEquals(Map.of("PYTHONPATH", "/scripts", "PYTHONHOME", "/home"), extended.variables());
		assertEquals(List.of("python"), extended.args());
		assertEquals("", command.variables().get("PYTHONPATH"));
	}
}
