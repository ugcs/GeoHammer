package com.ugcs.geohammer.service.script.execution;

import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ScriptOutputRouter extends OutputStream {

	private static final Logger log = LoggerFactory.getLogger(ScriptOutputRouter.class);

	private final Map<Thread, LineOutputStream> outputs = new HashMap<>();

	private final LineOutputStream logOutput = new LineOutputStream();

	ScriptOutputRouter() {
		logOutput.connect(line -> log.info("Script output: {}", line));
	}

	void connect(Consumer<String> onLine) {
		LineOutputStream output = new LineOutputStream();
		output.connect(onLine);
		synchronized (outputs) {
			outputs.put(Thread.currentThread(), output);
		}
	}

	void disconnect() {
		LineOutputStream output;
		synchronized (outputs) {
			output = outputs.remove(Thread.currentThread());
		}
		if (output != null) {
			output.disconnect();
		}
	}

	@Override
	public void write(int b) {
		findOutput().write(b);
	}

	@Override
	public void write(byte @NonNull [] bytes, int offset, int length) {
		findOutput().write(bytes, offset, length);
	}

	private LineOutputStream findOutput() {
		synchronized (outputs) {
			LineOutputStream output = outputs.get(Thread.currentThread());
			if (output != null) {
				return output;
			}
			return outputs.size() == 1 ? outputs.values().iterator().next() : logOutput;
		}
	}
}
