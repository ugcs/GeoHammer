package com.ugcs.geohammer.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.domain.Aggregation;
import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.api.domain.FileSummary;
import com.ugcs.geohammer.api.domain.FileType;
import com.ugcs.geohammer.api.domain.FilterType;
import com.ugcs.geohammer.api.domain.GeoBounds;
import com.ugcs.geohammer.api.domain.GeoPoint;
import com.ugcs.geohammer.api.domain.GprSummary;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.api.domain.Line;
import com.ugcs.geohammer.api.domain.ScriptParameter;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.api.domain.SeriesStats;
import com.ugcs.geohammer.api.domain.SeriesSummary;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Text;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class McpAssemblers {

	private static final ObjectMapper mapper = new ObjectMapper();

	private McpAssemblers() {
	}

	// read json

	@Nullable
	public static String getString(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		return value != null && value.isTextual() ? value.asText() : null;
	}

	public static String getString(JsonNode node, String fieldName, String defaultValue) {
		String value = getString(node, fieldName);
		return value != null ? value : defaultValue;
	}

	public static String requireString(JsonNode node, String fieldName) {
		String value = getString(node, fieldName);
		if (Strings.isNullOrEmpty(value)) {
			throw new IllegalArgumentException("Missing required field: " + fieldName);
		}
		return value;
	}

	@Nullable
	public static Integer getInt(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.canConvertToInt()) {
			throw new IllegalArgumentException(fieldName + " must be an integer");
		}
		return value.asInt();
	}

	public static int getInt(JsonNode node, String fieldName, int defaultValue) {
		Integer value = getInt(node, fieldName);
		return value != null ? value : defaultValue;
	}

	public static int requireInt(JsonNode node, String fieldName) {
		Integer value = getInt(node, fieldName);
		if (value == null) {
			throw new IllegalArgumentException("Missing required field: " + fieldName);
		}
		return value;
	}

	@Nullable
	public static Double getDouble(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isNumber()) {
			throw new IllegalArgumentException(fieldName + " must be a number");
		}
		return value.asDouble();
	}

	public static double getDouble(JsonNode node, String fieldName, double defaultValue) {
		Double value = getDouble(node, fieldName);
		return value != null ? value : defaultValue;
	}

	public static double requireDouble(JsonNode node, String fieldName) {
		Double value = getDouble(node, fieldName);
		if (value == null) {
			throw new IllegalArgumentException("Missing required field: " + fieldName);
		}
		return value;
	}

	@Nullable
	public static Boolean getBoolean(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isBoolean()) {
			throw new IllegalArgumentException(fieldName + " must be true or false");
		}
		return value.asBoolean();
	}

	public static boolean getBoolean(JsonNode node, String fieldName, boolean defaultValue) {
		Boolean value = getBoolean(node, fieldName);
		return value != null ? value : defaultValue;
	}

	public static boolean requireBoolean(JsonNode node, String fieldName) {
		Boolean value = getBoolean(node, fieldName);
		if (value == null) {
			throw new IllegalArgumentException("Missing required field: " + fieldName);
		}
		return value;
	}

	@Nullable
	public static List<String> getStrings(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of strings");
		}
		List<String> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			if (!item.isTextual() || item.asText().isEmpty()) {
				throw new IllegalArgumentException(fieldName + " must be an array of non-empty strings");
			}
			result.add(item.asText());
		}
		return result;
	}

	@Nullable
	public static List<Integer> getInts(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of numbers");
		}
		List<Integer> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			if (!item.canConvertToInt()) {
				throw new IllegalArgumentException(fieldName + " must be an array of numbers");
			}
			result.add(item.asInt());
		}
		return result;
	}

	// a null item is kept as null
	@Nullable
	public static List<Number> getNumbers(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of numbers or nulls");
		}
		List<Number> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			if (item.isNull()) {
				result.add(null);
			} else if (item.isNumber()) {
				result.add(item.isIntegralNumber() && item.canConvertToInt()
						? item.asInt()
						: item.asDouble());
			} else {
				throw new IllegalArgumentException(fieldName + " must be an array of numbers or nulls");
			}
		}
		return result;
	}

	public static int @Nullable [] getIntArray(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of numbers");
		}
		int[] result = new int[value.size()];
		for (int i = 0; i < result.length; i++) {
			JsonNode item = value.get(i);
			if (!item.canConvertToInt()) {
				throw new IllegalArgumentException(fieldName + " must be an array of numbers");
			}
			result[i] = item.asInt();
		}
		return result;
	}

	// a null item becomes NaN
	public static double @Nullable [] getDoubleArray(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of numbers or nulls");
		}
		double[] result = new double[value.size()];
		for (int i = 0; i < result.length; i++) {
			JsonNode item = value.get(i);
			if (item.isNull()) {
				result[i] = Double.NaN;
			} else if (item.isNumber()) {
				result[i] = item.asDouble();
			} else {
				throw new IllegalArgumentException(fieldName + " must be an array of numbers or nulls");
			}
		}
		return result;
	}

	// a value that is not a string is kept as its JSON text
	@Nullable
	public static Map<String, String> getStringMap(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isObject()) {
			throw new IllegalArgumentException(fieldName + " must be an object");
		}
		Map<String, String> result = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> property : value.properties()) {
			JsonNode item = property.getValue();
			result.put(property.getKey(), item.isTextual() ? item.asText() : item.toString());
		}
		return result;
	}

	@Nullable
	public static List<GeoPoint> getGeoPoints(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of [latitude, longitude] pairs");
		}
		List<GeoPoint> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			result.add(Check.notNull(toGeoPoint(item)));
		}
		return result;
	}

	@Nullable
	public static GeoPoint toGeoPoint(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isArray() || node.size() != 2
				|| !node.get(0).isNumber() || !node.get(1).isNumber()) {
			throw new IllegalArgumentException("Node must be a [latitude, longitude] array");
		}
		return new GeoPoint(node.get(0).asDouble(), node.get(1).asDouble());
	}

	@Nullable
	public static List<ValueRange> getValueRanges(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of [start, end] pairs");
		}
		List<ValueRange> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			result.add(Check.notNull(toValueRange(item)));
		}
		return result;
	}

	@Nullable
	public static ValueRange toValueRange(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isArray() || node.size() != 2
				|| !node.get(0).canConvertToInt() || !node.get(1).canConvertToInt()) {
			throw new IllegalArgumentException("Node must be a [start, end] array");
		}
		return new ValueRange(node.get(0).asInt(), node.get(1).asInt());
	}

	@Nullable
	public static GeoBounds toGeoBounds(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isArray() || node.size() != 4
				|| !node.get(0).isNumber() || !node.get(1).isNumber()
				|| !node.get(2).isNumber() || !node.get(3).isNumber()) {
			throw new IllegalArgumentException("Node must be a [south, west, north, east] array");
		}
		return new GeoBounds(
				new GeoPoint(node.get(0).asDouble(), node.get(1).asDouble()),
				new GeoPoint(node.get(2).asDouble(), node.get(3).asDouble())
		);
	}

	// options of a grid filter that the node omits are taken from the default filter
	public static GridFilter toGridFilter(JsonNode node, GridFilter defaultFilter) {
		GridFilter gridFilter = new GridFilter(
				getDouble(node, "range_min", defaultFilter.rangeMin()),
				getDouble(node, "range_max", defaultFilter.rangeMax()),
				getBoolean(node, "analytic_signal", defaultFilter.analyticSignal()),
				getBoolean(node, "hill_shading", defaultFilter.hillShading()),
				getBoolean(node, "smoothing", defaultFilter.smoothing()),
				getString(node, "palette", defaultFilter.palette()),
				getString(node, "spectrum", defaultFilter.spectrum()));
		if (gridFilter.rangeMin() >= gridFilter.rangeMax()) {
			throw new IllegalArgumentException("range_min must be less than range_max, the range is "
					+ range(gridFilter.rangeMin(), gridFilter.rangeMax()));
		}
		return gridFilter;
	}

	@Nullable
	public static List<ScriptParameter> getScriptParameters(JsonNode node, String fieldName) {
		JsonNode value = node.get(fieldName);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(fieldName + " must be an array of objects");
		}
		List<ScriptParameter> result = new ArrayList<>(value.size());
		for (JsonNode item : value) {
			result.add(Check.notNull(toScriptParameter(item)));
		}
		return result;
	}

	@Nullable
	public static ScriptParameter toScriptParameter(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isObject()) {
			throw new IllegalArgumentException("Node must be a script parameter object");
		}
		// a number or a boolean given in place of a string is taken as its text
		JsonNode defaultValue = node.get("default_value");
		return new ScriptParameter(
				requireString(node, "name"),
				getString(node, "display_name"),
				getString(node, "description"),
				// tolerate "integer" for INTEGER
				requireString(node, "type").toUpperCase(Locale.ROOT),
				getBoolean(node, "required", false),
				defaultValue != null && !defaultValue.isNull() ? defaultValue.asText() : null,
				getStrings(node, "enum_values"),
				getDouble(node, "min"),
				getDouble(node, "max"),
				getBoolean(node, "visible"),
				getString(node, "semantic"));
	}

	public static FilterType toFilterType(String filter) {
		return switch (filter) {
			case "lowpass" -> FilterType.LOW_PASS;
			case "timelag" -> FilterType.TIME_LAG;
			case "running_median" -> FilterType.RUNNING_MEDIAN;
			default -> throw new IllegalArgumentException("Unknown filter: " + filter
					+ "; supported: lowpass, timelag, running_median");
		};
	}

	public static Aggregation toAggregation(String aggregate) {
		return switch (aggregate) {
			case "mean" -> Aggregation.MEAN;
			case "min" -> Aggregation.MIN;
			case "max" -> Aggregation.MAX;
			case "first" -> Aggregation.FIRST;
			default -> throw new IllegalArgumentException("Unknown aggregate: " + aggregate
					+ "; supported: mean, min, max, first");
		};
	}

	// write json

	public static String json(JsonNode node) {
		try {
			return mapper
					.writerWithDefaultPrettyPrinter()
					.writeValueAsString(node);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	public static ObjectNode newNode() {
		return mapper.createObjectNode();
	}

	public static ArrayNode newArrayNode() {
		return mapper.createArrayNode();
	}

	public static ArrayNode array(List<String> values) {
		ArrayNode array = mapper.createArrayNode();
		for (String value : values) {
			array.add(value);
		}
		return array;
	}

	public static ObjectNode text(String text) {
		ObjectNode node = mapper.createObjectNode();
		ArrayNode content = node.putArray("content");
		ObjectNode item = content.addObject();
		item.put("type", "text");
		item.put("text", text);
		return node;
	}

	public static ObjectNode text(JsonNode node) {
		return text(json(node));
	}

	public static ObjectNode error(String text) {
		ObjectNode node = text(text);
		node.put("isError", true);
		return node;
	}

	public static ObjectNode textWithImage(JsonNode node, byte[] png) {
		ObjectNode result = text(node);
		ObjectNode image = ((ArrayNode) result.get("content")).addObject();
		image.put("type", "image");
		image.put("data", Base64.getEncoder().encodeToString(png));
		image.put("mimeType", "image/png");
		return result;
	}

	public static ObjectNode descriptor(String name, String description) {
		ObjectNode descriptor = mapper.createObjectNode();
		descriptor.put("name", name);
		descriptor.put("description", description);
		return descriptor;
	}

	public static ObjectNode objectSchema() {
		ObjectNode schema = mapper.createObjectNode();
		schema.put("type", "object");
		schema.putObject("properties");
		return schema;
	}

	public static ObjectNode addProperty(ObjectNode schema, String name, String type, String description) {
		ObjectNode property = ((ObjectNode) schema.get("properties")).putObject(name);
		property.put("type", type);
		property.put("description", description);
		return property;
	}

	public static ObjectNode addArrayProperty(ObjectNode schema, String name, String itemType, String description) {
		ObjectNode property = addProperty(schema, name, "array", description);
		property.putObject("items").put("type", itemType);
		return property;
	}

	public static ObjectNode addEnumProperty(ObjectNode schema, String name, List<String> values, String description) {
		ObjectNode property = addProperty(schema, name, "string", description);
		property.set("enum", array(values));
		return property;
	}

	public static ObjectNode addFileProperty(ObjectNode schema) {
		ObjectNode property = addProperty(schema, "file", "string",
				"Name or full path of a file open in GeoHammer, see {{list_files}}.");
		addRequired(schema, "file");
		return property;
	}

	// optional properties that toGridFilter reads
	public static void addGridFilterProperties(ObjectNode schema, List<String> palettes, List<String> spectrums) {
		addProperty(schema, "range_min", "number",
				"Lower bound of the color scale in series units, lower values get the first color.");
		addProperty(schema, "range_max", "number",
				"Upper bound of the color scale in series units, higher values get the last color.");
		addProperty(schema, "analytic_signal", "boolean",
				"Show the analytic signal magnitude instead of the series values; the color scale "
				+ "then spans the signal values and range_min and range_max are not applied.");
		addProperty(schema, "smoothing", "boolean", "Apply Gaussian smoothing to the grid.");
		addProperty(schema, "hill_shading", "boolean", "Apply hill-shading to the grid colors.");
		addEnumProperty(schema, "palette", palettes,
				"Distribution of colors over the range: linear (uniform), gaussian (by the normal "
				+ "distribution of the values) or histogram (by value quantiles).");
		addEnumProperty(schema, "spectrum", spectrums, "Color spectrum.");
	}

	public static void addRequired(ObjectNode schema, String... names) {
		ArrayNode required = schema.withArrayProperty("required");
		for (String name : names) {
			required.add(name);
		}
	}

	public static String range(double min, double max) {
		return Text.formatNumber(min) + ".." + Text.formatNumber(max);
	}

	public static String fileType(FileType type) {
		return switch (type) {
			case GPR -> "gpr";
			case CSV -> "csv";
			case SONAR -> "sonar";
			case NMEA -> "nmea";
		};
	}

	public static ObjectNode fileSummary(FileSummary fileSummary) {
		ObjectNode node = mapper.createObjectNode();
		node.put("name", fileSummary.name());
		node.put("path", fileSummary.path());
		node.put("type", fileType(fileSummary.type()));
		node.put("template_name", fileSummary.templateName());
		node.put("num_values", fileSummary.numValues());
		node.put("num_lines", fileSummary.numLines());
		node.put("num_series", fileSummary.numSeries());
		node.put("version", fileSummary.version());
		node.put("unsaved", fileSummary.unsaved());
		node.put("locked", fileSummary.locked());
		node.put("selected", fileSummary.selected());
		return node;
	}

	public static ObjectNode fileSampling(FileSampling fileSampling) {
		ObjectNode node = mapper.createObjectNode();
		node.put("start_time", toIsoTime(fileSampling.startTime()));
		node.put("end_time", toIsoTime(fileSampling.endTime()));
		node.put("duration_seconds", fileSampling.durationSeconds());
		Double sampleRate = fileSampling.sampleRate();
		if (sampleRate != null) {
			node.put("sample_rate", sampleRate);
		}
		Double positionRate = fileSampling.positionRate();
		if (positionRate != null) {
			node.put("position_rate", positionRate);
		}
		Double samplesPerPosition = fileSampling.samplesPerPosition();
		if (samplesPerPosition != null) {
			node.put("samples_per_position", samplesPerPosition);
		}
		return node;
	}

	public static ObjectNode line(Line line) {
		ObjectNode node = mapper.createObjectNode();
		node.put("index", line.index());
		node.set("range", valueRange(line.range()));
		return node;
	}

	public static ObjectNode seriesSummary(SeriesSummary seriesSummary) {
		ObjectNode node = mapper.createObjectNode();
		node.put("name", seriesSummary.name());
		if (!Strings.isNullOrEmpty(seriesSummary.semantic())) {
			node.put("semantic", seriesSummary.semantic());
		}
		if (!Strings.isNullOrEmpty(seriesSummary.unit())) {
			node.put("unit", seriesSummary.unit());
		}
		if (!Strings.isNullOrEmpty(seriesSummary.description())) {
			node.put("description", seriesSummary.description());
		}
		node.put("visible", seriesSummary.visible());
		node.put("read_only", seriesSummary.readOnly());
		node.put("selected", seriesSummary.selected());
		return node;
	}

	public static ArrayNode seriesValues(double[] seriesValues) {
		ArrayNode node = mapper.createArrayNode();
		for (double value : seriesValues) {
			if (Double.isNaN(value)) {
				node.addNull();
			} else {
				node.add(value);
			}
		}
		return node;
	}

	public static ObjectNode valueRange(ValueRange range) {
		ObjectNode node = mapper.createObjectNode();
		node.put("start", range.start());
		node.put("end", range.end());
		node.put("count", range.size());
		return node;
	}

	public static ObjectNode seriesStats(SeriesStats seriesStats) {
		ObjectNode node = mapper.createObjectNode();
		node.set("range", valueRange(seriesStats.range()));
		node.put("num_nulls", seriesStats.numNulls());
		if (seriesStats.numNulls() == seriesStats.range().size()) {
			return node;
		}
		node.put("min", seriesStats.min());
		node.put("max", seriesStats.max());
		node.put("mean", seriesStats.mean());
		node.put("stddev", seriesStats.stddev());
		node.put("median", seriesStats.median());
		node.put("percentile1", seriesStats.percentile1());
		node.put("percentile5", seriesStats.percentile5());
		node.put("percentile25", seriesStats.percentile25());
		node.put("percentile75", seriesStats.percentile75());
		node.put("percentile95", seriesStats.percentile95());
		node.put("percentile99", seriesStats.percentile99());
		return node;
	}

	public static ObjectNode gprSummary(GprSummary gprSummary) {
		ObjectNode node = mapper.createObjectNode();
		node.put("num_traces", gprSummary.numTraces());
		node.put("num_samples", gprSummary.numSamples());
		node.put("sample_interval_nanos", gprSummary.sampleIntervalNanos());
		node.put("air_sample_length", gprSummary.airSampleLength());
		node.put("soil_sample_length", gprSummary.soilSampleLength());
		node.put("air_sample_density", gprSummary.airSampleDensity());
		node.put("background_removed", gprSummary.backgroundRemoved());
		return node;
	}

	public static ArrayNode gprSamples(double[][] gprSamples) {
		ArrayNode node = mapper.createArrayNode();
		for (double[] gprTrace : gprSamples) {
			ArrayNode item = node.addArray();
			for (double gprSample : gprTrace) {
				if (Double.isNaN(gprSample)) {
					item.addNull();
				} else {
					item.add(gprSample);
				}
			}
		}
		return node;
	}

	public static ObjectNode gridParams(GridParams gridParams) {
		ObjectNode node = mapper.createObjectNode();
		node.put("cell_size", gridParams.cellSize());
		node.put("blanking_distance", gridParams.blankingDistance());
		return node;
	}

	public static ObjectNode gridSummary(GridSummary gridSummary) {
		ObjectNode node = mapper.createObjectNode();
		node.put("series_name", gridSummary.seriesName());
		node.set("grid_params", gridParams(gridSummary.params()));
		node.put("width", gridSummary.width());
		node.put("height", gridSummary.height());
		node.set("bounds", geoBounds(gridSummary.bounds()));
		return node;
	}

	public static ObjectNode gridFilter(GridFilter gridFilter) {
		ObjectNode node = mapper.createObjectNode();
		node.put("range_min", gridFilter.rangeMin());
		node.put("range_max", gridFilter.rangeMax());
		node.put("analytic_signal", gridFilter.analyticSignal());
		node.put("hill_shading", gridFilter.hillShading());
		node.put("smoothing", gridFilter.smoothing());
		node.put("palette", gridFilter.palette());
		node.put("spectrum", gridFilter.spectrum());
		return node;
	}

	public static ObjectNode scriptSchema(ScriptSchema scriptSchema) {
		ObjectNode node = mapper.createObjectNode();
		node.put("file_name", scriptSchema.fileName());
		node.put("display_name", scriptSchema.displayName());
		if (!Strings.isNullOrEmpty(scriptSchema.description())) {
			node.put("description", scriptSchema.description());
		}
		ArrayNode templates = node.putArray("templates");
		for (String template : scriptSchema.templates()) {
			templates.add(template);
		}
		if (!Nulls.isNullOrEmpty(scriptSchema.operatingSystems())) {
			node.set("operating_systems", array(scriptSchema.operatingSystems()));
		}
		node.put("embedded", scriptSchema.embedded());
		ArrayNode parameters = node.putArray("parameters");
		for (ScriptParameter parameter : scriptSchema.parameters()) {
			// hidden parameters are resolved by GeoHammer and cannot be passed
			if (Boolean.FALSE.equals(parameter.visible())) {
				continue;
			}
			parameters.add(scriptParameter(parameter));
		}
		return node;
	}

	public static ObjectNode scriptParameter(ScriptParameter scriptParameter) {
		ObjectNode node = mapper.createObjectNode();
		node.put("name", scriptParameter.name());
		node.put("display_name", scriptParameter.displayName());
		if (!Strings.isNullOrEmpty(scriptParameter.description())) {
			node.put("description", scriptParameter.description());
		}
		node.put("type", scriptParameter.type());
		node.put("required", scriptParameter.required());
		if (!Strings.isNullOrEmpty(scriptParameter.defaultValue())) {
			node.put("default_value", scriptParameter.defaultValue());
		}
		if (!Nulls.isNullOrEmpty(scriptParameter.enumValues())) {
			node.set("enum_values", array(scriptParameter.enumValues()));
		}
		if (scriptParameter.min() != null) {
			node.put("min", scriptParameter.min());
		}
		if (scriptParameter.max() != null) {
			node.put("max", scriptParameter.max());
		}
		if (scriptParameter.visible() != null) {
			node.put("visible", scriptParameter.visible());
		}
		if (!Strings.isNullOrEmpty(scriptParameter.semantic())) {
			node.put("semantic", scriptParameter.semantic());
		}
		return node;
	}

	public static ObjectNode scriptResult(ScriptResult scriptResult) {
		ObjectNode node = mapper.createObjectNode();
		node.put("succeeded", scriptResult.succeeded());
		if (!Strings.isNullOrEmpty(scriptResult.output())) {
			node.put("output", scriptResult.output());
		}
		if (!Strings.isNullOrEmpty(scriptResult.error())) {
			node.put("error", scriptResult.error());
		}
		return node;
	}

	// [south, west, north, east], as toGeoBounds reads it
	private static ArrayNode geoBounds(GeoBounds geoBounds) {
		ArrayNode node = mapper.createArrayNode();
		node.add(geoBounds.min().latitude());
		node.add(geoBounds.min().longitude());
		node.add(geoBounds.max().latitude());
		node.add(geoBounds.max().longitude());
		return node;
	}

	private static String toIsoTime(double epochSeconds) {
		return Instant.ofEpochMilli(Math.round(epochSeconds * 1000.0)).toString();
	}
}
