package com.ugcs.geohammer.service.script.execution;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

final class LineOutputStream extends OutputStream {

	private final ByteArrayOutputStream line = new ByteArrayOutputStream();

	@Nullable
	private Consumer<String> onLine;

	synchronized void connect(Consumer<String> onLine) {
		line.reset();
		this.onLine = onLine;
	}

	synchronized void disconnect() {
		passLine();
		onLine = null;
	}

	@Override
	public synchronized void write(int b) {
		if (b == '\n') {
			passLine();
		} else {
			line.write(b);
		}
	}

	@Override
	public synchronized void write(byte @NonNull [] bytes, int offset, int length) {
		for (int i = offset; i < offset + length; i++) {
			write(bytes[i]);
		}
	}

	private void passLine() {
		if (line.size() == 0) {
			return;
		}
		String text = line.toString(StandardCharsets.UTF_8);
		line.reset();
		if (onLine != null) {
			onLine.accept(text);
		}
	}
}
