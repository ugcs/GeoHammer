package com.ugcs.geohammer.service.script.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.gpr.GprFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.format.svlog.SonarFile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScriptSourceTypeTest {

	@Test
	void embeddedScriptReadsRowsOfCsvAndNmeaFiles() throws Exception {
		ScriptMetadata metadata = createMetadata(true);

		assertEquals(ScriptSourceType.DATA, ScriptSourceType.of(new CsvFile(null), metadata));
		assertEquals(ScriptSourceType.DATA, ScriptSourceType.of(new NmeaFile(), metadata));
	}

	@Test
	void embeddedScriptReadsCopyOfGprAndSonarFiles() throws Exception {
		ScriptMetadata metadata = createMetadata(true);

		assertEquals(ScriptSourceType.RAW, ScriptSourceType.of(new GprFile(), metadata));
		assertEquals(ScriptSourceType.RAW, ScriptSourceType.of(new SonarFile(), metadata));
	}

	@Test
	void externalScriptReadsCopyOfEveryFile() throws Exception {
		ScriptMetadata metadata = createMetadata(false);

		assertEquals(ScriptSourceType.RAW, ScriptSourceType.of(new CsvFile(null), metadata));
		assertEquals(ScriptSourceType.RAW, ScriptSourceType.of(new NmeaFile(), metadata));
		assertEquals(ScriptSourceType.RAW, ScriptSourceType.of(new GprFile(), metadata));
	}

	private static ScriptMetadata createMetadata(boolean embedded) throws Exception {
		return new ObjectMapper().readValue("""
				{"filename": "test.py", "display_name": "Test", "parameters": [], "templates": ["csv"],
				 "embedded": %s}
				""".formatted(embedded), ScriptMetadata.class);
	}
}
