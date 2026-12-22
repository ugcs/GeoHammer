package com.ugcs.geohammer.service.script.model;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScriptMetadataTest {

	private static final String DESCRIPTION = """
			{
			  "filename": "test.py",
			  "display_name": "Test",
			  "templates": ["csv"],
			  "parameters": [
			    {"name": "window", "type": "INTEGER"},
			    {"name": "line", "type": "LINE_INDEX"},
			    {"name": "threshold", "type": "DOUBLE"},
			    {"name": "clear-marks", "type": "BOOLEAN"},
			    {"name": "column", "type": "COLUMN_NAME"},
			    {"name": "mode", "type": "ENUM", "enum_values": ["fast", "exact"]},
			    {"name": "order", "type": "INTEGER"}
			  ]
			}
			""";

	@Test
	void readsStepwiseUndo() throws Exception {
		String description = DESCRIPTION.replaceFirst("\\{", "{\"embedded\": true, \"stepwise_undo\": true,");

		assertTrue(new ObjectMapper().readValue(description, ScriptMetadata.class).stepwiseUndo());
		assertFalse(createMetadata().stepwiseUndo());
	}

	@Test
	void convertsValuesToDeclaredTypes() throws Exception {
		Map<String, String> values = new HashMap<>();
		values.put("window", "101");
		values.put("line", "2");
		values.put("threshold", "5");
		values.put("clear-marks", "false");
		values.put("column", "TMI");
		values.put("mode", "exact");

		Map<String, Object> params = createMetadata().parseParameters(values);

		assertEquals(101, params.get("window"));
		assertEquals(2, params.get("line"));
		assertEquals(5.0, params.get("threshold"));
		assertEquals(false, params.get("clear-marks"));
		assertEquals("TMI", params.get("column"));
		assertEquals("exact", params.get("mode"));
	}

	@Test
	void emptyAndMissingValuesAreNull() throws Exception {
		Map<String, Object> params = createMetadata().parseParameters(Map.of("order", ""));

		assertNull(params.get("order"));
		assertNull(params.get("window"));
	}

	@Test
	void undeclaredValuesStayStrings() throws Exception {
		Map<String, Object> params = createMetadata().parseParameters(Map.of("extra", "42"));

		assertEquals("42", params.get("extra"));
	}

	private static ScriptMetadata createMetadata() throws Exception {
		return new ObjectMapper().readValue(DESCRIPTION, ScriptMetadata.class);
	}
}
