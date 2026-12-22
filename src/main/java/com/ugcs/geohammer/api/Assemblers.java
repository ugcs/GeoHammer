package com.ugcs.geohammer.api;

import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.api.domain.FileSummary;
import com.ugcs.geohammer.api.domain.FileType;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.api.domain.Line;
import com.ugcs.geohammer.api.domain.ScriptParameter;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.api.domain.SeriesSummary;
import com.ugcs.geohammer.api.domain.GprSummary;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.format.svlog.SonarFile;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.model.Range;
import com.ugcs.geohammer.model.Semantic;
import com.ugcs.geohammer.model.template.DataMapping;
import com.ugcs.geohammer.model.template.Template;
import com.ugcs.geohammer.model.template.data.SensorData;
import com.ugcs.geohammer.service.gridding.GriddingFilter;
import com.ugcs.geohammer.service.gridding.GriddingParams;
import com.ugcs.geohammer.service.gridding.GriddingResult;
import com.ugcs.geohammer.service.palette.PaletteType;
import com.ugcs.geohammer.service.palette.SpectrumType;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType;
import com.ugcs.geohammer.service.survey.SurveySampling;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Templates;
import jep.NDArray;

import java.io.File;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Assemblers {

	private static final String SCRIPT_EXTENSION = ".py";

	// matches any CSV file
	private static final String CSV_TEMPLATE = "csv";

	private Assemblers() {
	}

	public static ValueRange toValueRange(IndexRange range) {
		if (range == null) {
			return null;
		}
		return new ValueRange(range.from(), range.to());
	}

	public static FileType toFileType(SgyFile file) {
		if (file == null) {
			return null;
		}
		return switch (file) {
			case TraceFile traceFile -> FileType.GPR;
			case CsvFile csvFile -> FileType.CSV;
			case SonarFile sonarFile -> FileType.SONAR;
			case NmeaFile nmeaFile -> FileType.NMEA;
			default -> throw new IllegalStateException("Unknown file type: " + file.getClass().getSimpleName());
		};
	}

	public static FileSummary toFileSummary(SgyFile file, boolean selected) {
		if (file == null) {
			return null;
		}
		File source = file.getFile();
		int numSeries = 0;
		if (!(file instanceof TraceFile)) {
			ColumnSchema schema = GeoData.getSchema(file.getGeoData());
			numSeries = schema != null ? schema.numColumns() : 0;
		}
		return new FileSummary(
				source != null ? source.getName() : null,
				source != null ? source.getAbsolutePath() : null,
				toFileType(file),
				Templates.getTemplateName(file),
				file.numTraces(),
				file.getLineRanges().size(),
				numSeries,
				file.getVersion(),
				file.isUnsaved(),
				file.isLockedByOther(),
				selected);
	}

	public static FileSampling toFileSampling(SurveySampling surveySampling) {
		if (surveySampling == null) {
			return null;
		}
		return new FileSampling(
				surveySampling.startTime(),
				surveySampling.endTime(),
				surveySampling.sampleRate(),
				surveySampling.positionRate(),
				surveySampling.samplesPerPosition());
	}

	public static GprSummary toGprSummary(TraceFile traceFile) {
		if (traceFile == null) {
			return null;
		}
		return new GprSummary(
				traceFile.numTraces(),
				traceFile.maxSamples(),
				traceFile.getSampleIntervalNanos(),
				traceFile.getSamplesToCmAir() / 100.0,
				traceFile.getSamplesToCmGrn() / 100.0,
				traceFile.getSamplesPerMeter(),
				traceFile.isBackgroundRemoved());
	}

	public static Line toLine(int lineIndex, IndexRange range) {
		if (range == null) {
			return null;
		}
		return new Line(lineIndex, toValueRange(range));
	}

	public static SeriesSummary toSeriesSummary(SgyFile file, Column column, boolean selected) {
		if (column == null) {
			return null;
		}
		return new SeriesSummary(
				column.getHeader(),
				Strings.emptyToNull(column.getSemantic()),
				Strings.emptyToNull(column.getUnit()),
				toColumnDescription(file, column),
				column.isDisplay(),
				column.isReadOnly(),
				selected);
	}

	private static String toColumnDescription(SgyFile file, Column column) {
		Check.notNull(column);
		Template template = Templates.getTemplate(file);
		if (template == null) {
			return null;
		}
		DataMapping mapping = template.getDataMapping();
		if (mapping == null) {
			return null;
		}
		SensorData columnMapping = mapping.getDataValueByHeader(column.getHeader());
		if (columnMapping == null) {
			return null;
		}
		return Strings.emptyToNull(columnMapping.getDescription());
	}

	public static GridSummary toGridSummary(GriddingResult result) {
		if (result == null) {
			return null;
		}
		float[][] grid = result.grid();
		return new GridSummary(
				result.seriesName(),
				toGridParams(result.params()),
				grid.length,
				grid.length > 0 ? grid[0].length : 0);
	}

	public static GridParams toGridParams(GriddingParams params) {
		if (params == null) {
			return null;
		}
		return new GridParams(params.cellSize(), params.blankingDistance());
	}

	public static GridFilter toGridFilter(GriddingFilter filter) {
		if (filter == null) {
			return null;
		}
		return new GridFilter(
				filter.range().getMin(),
				filter.range().getMax(),
				filter.analyticSignal(),
				filter.hillShading(),
				filter.smoothing(),
				toPaletteName(filter.paletteType()),
				toSpectrumName(filter.spectrumType()));
	}

	public static GriddingFilter toGriddingFilter(GridFilter filter) {
		if (filter == null) {
			return null;
		}
		return new GriddingFilter(
				new Range(filter.rangeMin(), filter.rangeMax()),
				filter.analyticSignal(),
				filter.hillShading(),
				filter.smoothing(),
				toPaletteType(filter.palette()),
				toSpectrumType(filter.spectrum()));
	}

	public static String toPaletteName(PaletteType paletteType) {
		return paletteType.name().toLowerCase(Locale.ROOT);
	}

	public static List<String> toPaletteNames(PaletteType[] paletteTypes) {
		List<String> paletteNames = new ArrayList<>(paletteTypes.length);
		for (PaletteType paletteType : paletteTypes) {
			paletteNames.add(toPaletteName(paletteType));
		}
		return paletteNames;
	}

	public static PaletteType toPaletteType(String palette) {
		for (PaletteType paletteType : PaletteType.values()) {
			if (toPaletteName(paletteType).equals(palette)) {
				return paletteType;
			}
		}
		throw new IllegalArgumentException("Unknown palette: " + palette
				+ "; palettes: " + String.join(", ", toPaletteNames(PaletteType.values())));
	}

	public static String toSpectrumName(SpectrumType spectrumType) {
		return spectrumType.name().toLowerCase(Locale.ROOT);
	}

	public static List<String> toSpectrumNames(SpectrumType[] spectrumTypes) {
		List<String> spectrumNames = new ArrayList<>(spectrumTypes.length);
		for (SpectrumType spectrumType : spectrumTypes) {
			spectrumNames.add(toSpectrumName(spectrumType));
		}
		return spectrumNames;
	}

	public static SpectrumType toSpectrumType(String spectrumName) {
		for (SpectrumType spectrumType : SpectrumType.values()) {
			if (toSpectrumName(spectrumType).equals(spectrumName)) {
				return spectrumType;
			}
		}
		throw new IllegalArgumentException("Unknown spectrum: " + spectrumName
				+ "; spectrums: " + String.join(", ", toSpectrumNames(SpectrumType.values())));
	}

	public static String toSemanticName(Semantic semantic) {
		return semantic.getName();
	}

	public static List<String> toSemanticsNames(Semantic[] semantics) {
		List<String> semanticNames = new ArrayList<>(semantics.length);
		for (Semantic semantic : semantics) {
			semanticNames.add(toSemanticName(semantic));
		}
		return semanticNames;
	}

	public static ScriptSchema toScriptSchema(ScriptMetadata metadata) {
		if (metadata == null) {
			return null;
		}
		List<ScriptParameter> parameters = new ArrayList<>();
		for (com.ugcs.geohammer.service.script.model.ScriptParameter parameter : Nulls.toEmpty(metadata.parameters())) {
			parameters.add(toScriptParameter(parameter));
		}
		return new ScriptSchema(
				metadata.filename(),
				metadata.displayName(),
				List.copyOf(Nulls.toEmpty(metadata.templates())),
				metadata.operatingSystems(),
				parameters);
	}

	// the file name may omit the extension; the display name defaults to the file name without
	// the extension and the templates to any CSV file
	public static ScriptMetadata fromScriptSchema(ScriptSchema schema) {
		if (schema == null) {
			return null;
		}
		String fileName = schema.fileName().endsWith(SCRIPT_EXTENSION)
				? schema.fileName()
				: schema.fileName() + SCRIPT_EXTENSION;
		String displayName = !Strings.isNullOrEmpty(schema.displayName())
				? schema.displayName()
				: FileNames.removeExtension(fileName);
		List<com.ugcs.geohammer.service.script.model.ScriptParameter> parameters = new ArrayList<>();
		for (ScriptParameter parameter : schema.parameters()) {
			parameters.add(fromScriptParameter(parameter));
		}
		List<String> templates = new ArrayList<>();
		for (String template : schema.templates()) {
			if (!Strings.isNullOrBlank(template)) {
				templates.add(template.trim());
			}
		}
		if (templates.isEmpty()) {
			// a script with no templates is never offered in the UI
			templates.add(CSV_TEMPLATE);
		}
		return new ScriptMetadata(fileName, displayName, parameters, templates, schema.operatingSystems(), false);
	}

	public static ScriptParameter toScriptParameter(com.ugcs.geohammer.service.script.model.ScriptParameter parameter) {
		if (parameter == null) {
			return null;
		}
		return new ScriptParameter(
				parameter.name(),
				parameter.displayName(),
				parameter.type() != null ? parameter.type().name() : null,
				parameter.required(),
				Strings.emptyToNull(parameter.defaultValue()),
				parameter.enumValues(),
				parameter.min(),
				parameter.max(),
				parameter.isVisible(),
				parameter.semantic());
	}

	public static com.ugcs.geohammer.service.script.model.ScriptParameter fromScriptParameter(ScriptParameter parameter) {
		if (parameter == null) {
			return null;
		}
		return new com.ugcs.geohammer.service.script.model.ScriptParameter(
				parameter.name(),
				parameter.displayName(),
				toScriptParameterType(parameter.type()),
				parameter.defaultValue(),
				parameter.required(),
				parameter.enumValues(),
				parameter.min(),
				parameter.max(),
				parameter.visible(),
				parameter.semantic());
	}

	public static ParameterType toScriptParameterType(String type) {
		for (ParameterType parameterType : ParameterType.values()) {
			if (parameterType.name().equalsIgnoreCase(type)) {
				return parameterType;
			}
		}
		List<String> typeNames = new ArrayList<>();
		for (ParameterType parameterType : ParameterType.values()) {
			typeNames.add(parameterType.name());
		}
		throw new IllegalArgumentException("Unknown script parameter type: " + type
				+ "; types: " + String.join(", ", typeNames));
	}

	public static ScriptResult toScriptResult(Result<String> result) {
		if (result == null) {
			return null;
		}
		Exception error = result.error();
		String message = null;
		if (error != null) {
			message = error.getMessage() != null ? error.getMessage() : error.toString();
		}
		return new ScriptResult(result.isSuccess(), result.value(), message);
	}

	public static NDArray<double[]> toNumberArray(List<Object> values) {
		double[] numbers = new double[values.size()];
		for (int i = 0; i < numbers.length; i++) {
			numbers[i] = values.get(i) instanceof Number number ? number.doubleValue() : Double.NaN;
		}
		return new NDArray<>(numbers);
	}

	public static List<Number> toNumbers(NDArray<?> array) {
		Object data = getArrayData(array);
		int length = Array.getLength(data);
		List<Number> numbers = new ArrayList<>(length);
		for (int i = 0; i < length; i++) {
			double number = getNumber(data, i, array.isUnsigned());
			numbers.add(Double.isNaN(number) ? null : number);
		}
		return numbers;
	}

	public static List<Integer> toIndices(NDArray<?> array) {
		Object data = getArrayData(array);
		int length = Array.getLength(data);
		List<Integer> indices = new ArrayList<>(length);
		for (int i = 0; i < length; i++) {
			indices.add(Math.toIntExact(getInteger(data, i, array.isUnsigned())));
		}
		return indices;
	}

	private static double getNumber(Object data, int index, boolean unsigned) {
		if (data instanceof boolean[] flags) {
			return flags[index] ? 1 : 0;
		}
		if (!unsigned) {
			return Array.getDouble(data, index);
		}
		long value = getInteger(data, index, true);
		return value >= 0 ? value : Double.parseDouble(Long.toUnsignedString(value));
	}

	// Java has no unsigned types: Jep passes the bits of unsigned numbers in an array of the signed type
	private static long getInteger(Object data, int index, boolean unsigned) {
		long value = Array.getLong(data, index);
		if (!unsigned) {
			return value;
		}
		return switch (data) {
			case byte[] bytes -> Byte.toUnsignedLong(bytes[index]);
			case short[] shorts -> Short.toUnsignedLong(shorts[index]);
			case int[] ints -> Integer.toUnsignedLong(ints[index]);
			default -> value;
		};
	}

	private static Object getArrayData(NDArray<?> array) {
		Check.notNull(array);
		Check.condition(array.getDimensions().length == 1, "Array must be one-dimensional");
		return array.getData();
	}
}
