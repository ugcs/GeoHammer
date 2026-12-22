package com.ugcs.geohammer.service.script.execution;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.api.Api;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptSourceType;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.service.script.source.DataSource;
import com.ugcs.geohammer.service.script.source.RawSource;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.service.script.source.ScriptSource;
import com.ugcs.geohammer.service.script.source.TemporaryCopyService;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.view.status.Status;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class EmbeddedScriptExecutor extends ScriptExecutor {

	private final JepInterpreter jepInterpreter;

	// resolved on use: the API itself depends on the script runner
	private final ObjectProvider<Api> apiProvider;

	private final TemporaryCopyService temporaryCopyService;

	private final EventSender eventSender;

	private final EventsFactory eventsFactory;

	public EmbeddedScriptExecutor(JepInterpreter jepInterpreter, ObjectProvider<Api> apiProvider,
			TemporaryCopyService temporaryCopyService, EventSender eventSender, EventsFactory eventsFactory,
			Status status) {
		super(status);
		this.jepInterpreter = jepInterpreter;
		this.apiProvider = apiProvider;
		this.temporaryCopyService = temporaryCopyService;
		this.eventSender = eventSender;
		this.eventsFactory = eventsFactory;
	}

	public boolean isCalledByScript() {
		return jepInterpreter.isCalledByScript();
	}

	@Override
	protected void execute(SgyFile sgyFile, File scriptFile, ScriptMetadata metadata,
			Map<String, String> parameters, Consumer<String> onOutput)
			throws IOException, InterruptedException, ScriptValidationException {
		Check.notNull(sgyFile);
		Check.notNull(scriptFile);
		Check.notNull(metadata);

		IndexRange lineRange = metadata.getLineRange(sgyFile, parameters);
		eventSender.send(eventsFactory.createScriptExecutionStartedEvent(metadata.filename()));
		Map<String, Object> typedParameters = metadata.parseParameters(metadata.resolveParameters(sgyFile, parameters));
		ScriptSourceType sourceType = ScriptSourceType.of(sgyFile, metadata);
		File copy = null;
		ScriptSource source;
		switch (sourceType) {
			case RAW -> {
				copy = temporaryCopyService.create(sgyFile, lineRange);
				source = new RawSource(copy.getAbsolutePath());
			}
			case DATA -> {
				ValueRange range = lineRange != null
						? new ValueRange(lineRange.from(), lineRange.to())
						: new ValueRange(0, sgyFile.getGeoData().size());
				source = new DataSource(Check.notNull(sgyFile.getFile()).getAbsolutePath(), range);
			}
			default -> throw new IllegalStateException("Unsupported source type: " + sourceType);
		}
		try {
			ScriptContext context = new ScriptContext(apiProvider.getObject(), List.of(source), typedParameters);
			jepInterpreter.execute(scriptFile, context, onOutput);
			if (copy != null && !metadata.hasLineParameter()) {
				temporaryCopyService.loadBack(sgyFile, copy);
			}
		} finally {
			if (copy != null) {
				temporaryCopyService.delete(copy);
			}
		}
	}
}
