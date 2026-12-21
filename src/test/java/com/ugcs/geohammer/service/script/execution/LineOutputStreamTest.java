package com.ugcs.geohammer.service.script.execution;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LineOutputStreamTest {

	private final LineOutputStream stream = new LineOutputStream();

	private final List<String> lines = new ArrayList<>();

	@Test
	void passesEachLineWhenItEnds() {
		stream.connect(lines::add);

		write("first\nsec");
		assertEquals(List.of("first"), lines);
		write("ond\n");

		assertEquals(List.of("first", "second"), lines);
	}

	@Test
	void decodesCharacterSplitBetweenWrites() {
		stream.connect(lines::add);
		byte[] bytes = "строка\n".getBytes(StandardCharsets.UTF_8);

		stream.write(bytes, 0, 3);
		stream.write(bytes, 3, bytes.length - 3);

		assertEquals(List.of("строка"), lines);
	}

	@Test
	void dropsEmptyLines() {
		stream.connect(lines::add);

		write("line\n\n");

		assertEquals(List.of("line"), lines);
	}

	@Test
	void disconnectPassesLastLineWithoutBreak() {
		stream.connect(lines::add);
		write("last");

		stream.disconnect();

		assertEquals(List.of("last"), lines);
	}

	@Test
	void dropsTextWhileDisconnected() {
		stream.connect(lines::add);
		stream.disconnect();

		write("late\n");
		List<String> next = new ArrayList<>();
		stream.connect(next::add);
		write("next\n");

		assertEquals(List.of(), lines);
		assertEquals(List.of("next"), next);
	}

	private void write(String text) {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		stream.write(bytes, 0, bytes.length);
	}
}
