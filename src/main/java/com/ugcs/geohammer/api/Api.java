package com.ugcs.geohammer.api;

import com.ugcs.geohammer.analytics.EventSender;
import com.ugcs.geohammer.analytics.EventsFactory;
import com.ugcs.geohammer.api.domain.Aggregation;
import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.api.domain.FileSummary;
import com.ugcs.geohammer.api.domain.FileType;
import com.ugcs.geohammer.api.domain.FilterType;
import com.ugcs.geohammer.api.domain.GeoBounds;
import com.ugcs.geohammer.api.domain.GeoPoint;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.api.domain.Line;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.api.domain.SeriesStats;
import com.ugcs.geohammer.api.domain.SeriesSummary;
import com.ugcs.geohammer.api.domain.GprSummary;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.api.service.CsvService;
import com.ugcs.geohammer.api.service.FileService;
import com.ugcs.geohammer.api.service.ImageService;
import com.ugcs.geohammer.api.service.MarkService;
import com.ugcs.geohammer.api.service.ScriptService;
import com.ugcs.geohammer.api.service.SeriesService;
import com.ugcs.geohammer.api.service.GprService;
import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.csv.parser.Parser;
import com.ugcs.geohammer.map.layer.GridLayer;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.model.LatLon;
import com.ugcs.geohammer.model.MapField;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.Range;
import com.ugcs.geohammer.model.Semantic;
import com.ugcs.geohammer.model.event.FilterAppliedEvent;
import com.ugcs.geohammer.model.event.WhatChanged;
import com.ugcs.geohammer.model.undo.FileSnapshot;
import com.ugcs.geohammer.model.undo.UndoFrame;
import com.ugcs.geohammer.model.undo.UndoModel;
import com.ugcs.geohammer.service.TraceTransform;
import com.ugcs.geohammer.service.gridding.GriddingFilter;
import com.ugcs.geohammer.service.gridding.GriddingParams;
import com.ugcs.geohammer.service.gridding.GriddingResult;
import com.ugcs.geohammer.service.gridding.GriddingService;
import com.ugcs.geohammer.service.gridding.GriddingSettings;
import com.ugcs.geohammer.service.palette.PaletteType;
import com.ugcs.geohammer.service.palette.SpectrumType;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.source.DataSource;
import com.ugcs.geohammer.service.script.source.ScriptContext;
import com.ugcs.geohammer.service.script.source.ScriptSource;
import com.ugcs.geohammer.service.survey.SurveySampling;
import com.ugcs.geohammer.service.survey.SurveyService;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Resources;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import javafx.geometry.Point2D;
import jep.NDArray;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.OptionalDouble;
import java.util.concurrent.Callable;

@Component
public class Api {

	// zoom at which a crop polygon is projected to screen coordinates
	private static final int CROP_ZOOM = 28;

	private static final String API_REFERENCE_PATH = "api-reference.md";

	private final Model model;

	private final UndoModel undoModel;

	private final FileService fileService;

	private final SurveyService surveyService;

	private final TraceTransform traceTransform;

	private final MarkService markService;

	private final SeriesService seriesService;

	private final CsvService csvService;

	private final GriddingService griddingService;

	private final GriddingSettings griddingSettings;

	private final GridLayer gridLayer;

	private final GprService gprService;

	private final ImageService imageService;

	private final ScriptService scriptService;

	private final EventSender eventSender;

	private final EventsFactory eventsFactory;

	public Api(
			Model model,
			UndoModel undoModel,
			FileService fileService,
			SurveyService surveyService,
			TraceTransform traceTransform,
			MarkService markService,
			SeriesService seriesService,
			CsvService csvService,
			GriddingService griddingService,
			GriddingSettings griddingSettings,
			GridLayer gridLayer,
			GprService gprService,
			ImageService imageService,
			ScriptService scriptService,
			EventSender eventSender,
			EventsFactory eventsFactory) {
		this.model = Check.notNull(model);
		this.undoModel = Check.notNull(undoModel);
		this.fileService = Check.notNull(fileService);
		this.surveyService = Check.notNull(surveyService);
		this.traceTransform = Check.notNull(traceTransform);
		this.markService = Check.notNull(markService);
		this.seriesService = Check.notNull(seriesService);
		this.csvService = Check.notNull(csvService);
		this.griddingService = Check.notNull(griddingService);
		this.griddingSettings = Check.notNull(griddingSettings);
		this.gridLayer = Check.notNull(gridLayer);
		this.gprService = Check.notNull(gprService);
		this.imageService = Check.notNull(imageService);
		this.scriptService = Check.notNull(scriptService);
		this.eventSender = Check.notNull(eventSender);
		this.eventsFactory = Check.notNull(eventsFactory);
	}

	public NDArray<Object> toNdArray(Object data) {
		Check.notNull(data);

		// 1d array
		Class<?> elementType = data.getClass().getComponentType();
		if (elementType == null || !elementType.isArray()) {
			return new NDArray<>(data, Array.getLength(data));
		}

		// 2d array with equal-length rows
		int numRows = Array.getLength(data);
		int numColumns = numRows > 0
				? Array.getLength(Array.get(data, 0))
				: 0;
		Object flat = Array.newInstance(elementType.getComponentType(), numRows * numColumns);
		for (int i = 0; i < numRows; i++) {
			Object row = Array.get(data, i);
			Check.condition(Array.getLength(row) == numColumns,
					"Rows must have the same length");
			System.arraycopy(row, 0, flat, i * numColumns, numColumns);
		}
		return new NDArray<>(flat, numRows, numColumns);
	}

	public NDArray<Object> toNdArray(Object data, int numRows, int numColumns) {
		Check.notNull(data);
		return new NDArray<>(data, numRows, numColumns);
	}

	// reference of this API for the authors of embedded scripts, in Markdown
	public String getApiReference() throws IOException {
		try (InputStream in = Resources.get(API_REFERENCE_PATH)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	// PNG image of the app window as it is shown
	public byte[] getScreenshot() {
		return Tasks.submitOnFxAndAwait(imageService::getScreenshot);
	}

	public <V> V withLock(List<String> paths, @Nullable String origin, Callable<V> task) throws Exception {
		Check.notNull(paths);

		List<SgyFile> files = new ArrayList<>(paths.size());
		for (String path : paths) {
			files.add(fileService.resolveFile(path));
		}
		return SgyFile.withLock(files, origin, task);
	}

	public <V> V withUndo(String path, Callable<V> task) throws Exception {
		return withUndo(fileService.resolveFile(path), task);
	}

	private <V> V withUndo(SgyFile file, Callable<V> task) throws Exception {
		Check.notNull(file);
		Check.notNull(task);

		FileSnapshot<? extends SgyFile> snapshot = file.createSnapshot();
		V result;
		try {
			result = task.call();
		} catch (Exception e) {
			// a failed task leaves the file unchanged
			if (snapshot != null) {
				Tasks.submitOnFxAndAwait(() -> snapshot.restore(model));
				snapshot.discard();
			}
			throw e;
		}
		file.setUnsaved(true);
		Tasks.submitOnFxAndAwait(() -> {
			undoModel.push(UndoFrame.of(snapshot));
			model.reload(file);
		});
		return result;
	}

	// paths of the files of the last modification in the undo history if it was made
	// by the origin, otherwise no paths
	public List<String> listUndoFiles(String origin) {
		Check.notEmpty(origin);

		UndoFrame frame = undoModel.peek();
		if (frame == null || !origin.equals(frame.getOrigin())) {
			return List.of();
		}
		List<String> paths = new ArrayList<>();
		for (SgyFile file : undoModel.getFiles(frame)) {
			String path = fileService.getPath(file);
			if (path != null) {
				paths.add(path);
			}
		}
		return paths;
	}

	// undoes the last modification in the undo history if it was made by the origin;
	// returns the paths of the files it restored, no paths when nothing was undone
	public List<String> undo(String origin) {
		Check.notEmpty(origin);

		return Tasks.submitOnFxAndAwait(() -> {
			List<String> paths = listUndoFiles(origin);
			return undoModel.undo(origin) ? paths : List.of();
		});
	}

	public List<String> listSemantics() {
		return Assemblers.toSemanticsNames(Semantic.values());
	}

	public List<String> listPalettes() {
		return Assemblers.toPaletteNames(PaletteType.values());
	}

	public List<String> listSpectrums() {
		return Assemblers.toSpectrumNames(SpectrumType.values());
	}

	// files

	public List<FileApi> listFiles() {
		List<SgyFile> files = model.getFileManager().getFiles();
		List<FileApi> fileApis = new ArrayList<>(files.size());
		for (SgyFile file : files) {
			fileApis.add(new FileApi(file));
		}
		return fileApis;
	}

	public FileApi getFile(String path) {
		SgyFile file = fileService.resolveFile(path);
		return new FileApi(file);
	}

	public FileApi selectFile(String path) {
		FileApi file = getFile(path);
		file.select();
		return file;
	}

	public @Nullable FileApi getSelectedFile() {
		SgyFile file = fileService.getSelectedFile();
		return file != null ? new FileApi(file) : null;
	}

	public boolean isFileOpen(String path) {
		if (Strings.isNullOrEmpty(path)) {
			return false;
		}
		return model.getFileManager().getFile(new File(path).getAbsoluteFile()) != null;
	}

	public FileApi openFile(String path) throws IOException {
		SgyFile file = fileService.openFile(path);
		return new FileApi(file);
	}

	public List<ScriptApi> listScripts() throws IOException {
		List<ScriptMetadata> scripts = scriptService.listScripts();
		List<ScriptApi> scriptApis = new ArrayList<>(scripts.size());
		for (ScriptMetadata script : scripts) {
			scriptApis.add(new ScriptApi(script));
		}
		return scriptApis;
	}

	public ScriptApi getScript(String scriptName) throws IOException {
		ScriptMetadata script = scriptService.requireScript(scriptName);
		return new ScriptApi(script);
	}

	// writes a script to the scripts folder; the file name of the schema may omit the extension
	public ScriptApi createScript(ScriptSchema schema, String code, boolean overwrite) throws IOException {
		Check.notNull(schema);

		ScriptMetadata script = scriptService.createScript(
				Assemblers.fromScriptSchema(schema), code, overwrite);
		eventSender.send(eventsFactory.createMcpScriptCreatedEvent(script.filename()));
		return new ScriptApi(script);
	}

	// runs Python code that is not a stored script inside the app and waits until it finishes;
	// the code gets the open files as sources, no parameters, and works through script_context.api()
	public ScriptResult runScriptCode(String code) throws IOException, InterruptedException {
		List<ScriptSource> sources = new ArrayList<>();
		for (FileApi file : listFiles()) {
			sources.add(new DataSource(file.getPath()));
		}
		// a script context cannot be built without sources
		Check.condition(!sources.isEmpty(), "No open files to run script code on");

		ScriptContext context = new ScriptContext(this, sources, Map.of());
		Result<String> result = scriptService.runScriptCode(code, context);
		return Assemblers.toScriptResult(result);
	}

	// types that a script parameter may have
	public List<String> listScriptParameterTypes() {
		List<String> types = new ArrayList<>();
		for (com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType type
				: com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType.values()) {
			types.add(type.name());
		}
		return types;
	}

	public class FileApi {

		private final String path;

		private FileApi(String path) {
			this.path = Check.notEmpty(path);
		}

		private FileApi(SgyFile file) {
			this(fileService.getPath(file));
		}

		public String getPath() {
			return path;
		}

		public FileType getType() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toFileType(file);
		}

		public FileSummary getSummary() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toFileSummary(file, isSelected());
		}

		public @Nullable FileSampling getSampling() {
			SgyFile file = fileService.resolveFile(path);
			SurveySampling surveySampling = surveyService.getSampling(file);
			return Assemblers.toFileSampling(surveySampling);
		}

		public String getParserWarnings() {
			SgyFile file = fileService.resolveFile(path);
			if (file instanceof CsvFile csvFile) {
				Parser parser = csvFile.getParser();
				if (parser != null) {
					return parser.getWarnings().format();
				}
			}
			return Strings.empty();
		}

		public ValueRange getValueRange() {
			SgyFile file = fileService.resolveFile(path);
			return new ValueRange(0, file.numTraces());
		}

		public ValueRange getValueRange(int start, int count) {
			SgyFile file = fileService.resolveFile(path);
			int numValues = file.numTraces();
			start = Math.clamp(start, 0, numValues);
			count = Math.clamp(count, 0, numValues - start);
			return new ValueRange(start, start + count);
		}

		public void select() {
			SgyFile file = fileService.resolveFile(path);
			Tasks.submitOnFxAndAwait(() -> fileService.selectFile(file));
		}

		public boolean isSelected() {
			SgyFile file = fileService.resolveFile(path);
			return file.equals(fileService.getSelectedFile());
		}

		public byte[] getChartImage() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> imageService.getChartImage(file));
		}

		public List<Line> listLines() {
			SgyFile file = fileService.resolveFile(path);
			NavigableMap<Integer, IndexRange> ranges = file.getLineRanges();
			List<Line> lines = new ArrayList<>(ranges.size());
			for (Map.Entry<Integer, IndexRange> entry : ranges.entrySet()) {
				lines.add(Assemblers.toLine(entry.getKey(), entry.getValue()));
			}
			return lines;
		}

		public Line getLine(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			NavigableMap<Integer, IndexRange> ranges = file.getLineRanges();
			IndexRange range = ranges.get(lineIndex);
			Check.condition(range != null, "Line not found: " + lineIndex
					+ "; file lines: " + ranges.keySet());
			return Assemblers.toLine(lineIndex, range);
		}

		public void splitLine(int valueIndex) {
			SgyFile file = fileService.resolveFile(path);
			Check.indexInBounds(valueIndex, file.numTraces());
			Check.condition(!traceTransform.isStartOfLine(file, valueIndex),
					"Value " + valueIndex + " is already a start of a line");
			Tasks.submitOnFxAndAwait(() -> traceTransform.splitLine(file, valueIndex));
		}

		public void mergeLineWithNext(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			Line line = getLine(lineIndex);
			Check.condition(traceTransform.hasNextLine(file, line.range().start()),
					"Line " + lineIndex + " has no following line to merge with");
			Tasks.submitOnFxAndAwait(() -> traceTransform.mergeLineWithNext(file, line.range().start()));
		}

		public void removeLine(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			Line line = getLine(lineIndex);
			Tasks.submitOnFxAndAwait(() -> traceTransform.removeLine(file, line.index()));
		}

		public void cropToPolygon(List<GeoPoint> polygon) {
			Check.notNull(polygon);
			Check.condition(polygon.size() >= 3, "Polygon must have at least 3 vertices");

			SgyFile file = fileService.resolveFile(path);

			// the polygon is projected to screen coordinates at a fixed zoom, as the trace cutter does
			MapField field = new MapField(model.getMapField());
			field.setZoom(CROP_ZOOM);
			List<Point2D> cropArea = new ArrayList<>(polygon.size());
			for (GeoPoint vertex : polygon) {
				cropArea.add(field.latLonToScreen(new LatLon(vertex.latitude(), vertex.longitude())));
			}
			Tasks.submitOnFxAndAwait(() -> traceTransform.cropLines(List.of(file), field, cropArea));
		}

		public void cropToRanges(List<ValueRange> ranges) {
			Check.notNull(ranges);
			Check.condition(!ranges.isEmpty(), "No ranges specified");

			SgyFile file = fileService.resolveFile(path);
			List<GeoData> values = file.getGeoData();

			List<IndexRange> indexRanges = new ArrayList<>(ranges.size());
			int lastEnd = 0;
			for (ValueRange range : ranges) {
				Check.condition(range.start() < range.end(),
						"Invalid range: [" + range.start() + ", " + range.end() + ")");
				Check.condition(range.start() >= lastEnd,
						"Ranges must be ascending and not overlap");
				Check.rangeInBounds(range.start(), range.size(), values.size());

				lastEnd = range.end();
				indexRanges.add(new IndexRange(range.start(), range.end()));
			}

			ColumnSchema schema = GeoData.getSchema(values);
			Check.condition(schema != null && schema.getHeaderBySemantic(Semantic.LINE.getName()) != null,
					"File has no line column");
			Tasks.submitOnFxAndAwait(() -> traceTransform.cropLinesToRanges(file, indexRanges));
		}

		public int[] getMarks() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.getMarks(file));
		}

		public boolean addMark(int valueIndex) {
			return addMarks(new int[] { valueIndex }) > 0;
		}

		public int addMarks(int[] valueIndices) {
			Check.notNull(valueIndices);

			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.addMarks(file, valueIndices));
		}

		public boolean removeMark(int valueIndex) {
			return removeMarks(new int[] { valueIndex }) > 0;
		}

		public int removeMarks(int[] valueIndices) {
			Check.notNull(valueIndices);

			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.removeMarks(file, valueIndices));
		}

		public int removeAllMarks() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.removeMarks(file, null));
		}

		public List<SeriesApi> listSeries() {
			SgyFile file = fileService.resolveFile(path);
			List<SeriesApi> seriesApis = new ArrayList<>();
			ColumnSchema schema = GeoData.getSchema(file.getGeoData());
			if (schema != null) {
				for (Column column : schema) {
					seriesApis.add(new SeriesApi(path, column.getHeader()));
				}
			}
			return seriesApis;
		}

		public SeriesApi getSeries(String seriesName) {
			SgyFile file = fileService.resolveFile(path);
			Column column = seriesService.requireColumn(file, seriesName);
			return new SeriesApi(path, column.getHeader());
		}

		public @Nullable SeriesApi getSelectedSeries() {
			SgyFile file = fileService.resolveFile(path);
			String seriesName = seriesService.getSelectedSeriesName(file);
			return seriesName != null ? new SeriesApi(path, seriesName) : null;
		}

		public SeriesApi createSeries(String seriesName, @Nullable String unit, double[] values)
				throws Exception {
			SgyFile file = fileService.resolveFile(path);
			// checked before the series is created:
			// a failure after that would leave the series in the file
			int numValues = values != null ? values.length : 0;
			Check.condition(numValues <= file.numTraces(),
					"Too many values: " + numValues + ", file has " + file.numTraces() + " values");
			return withUndo(file, () -> {
				seriesService.createSeries(file, seriesName, unit);
				seriesService.setValues(file, seriesName, values, 0);
				return new SeriesApi(path, seriesName);
			});
		}

		public @Nullable GridSummary getGridSummary() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toGridSummary(gridLayer.getResult(file));
		}

		public @Nullable Double estimateLineSpacing() {
			SgyFile file = fileService.resolveFile(path);
			OptionalDouble lineSpacing = surveyService.estimateLineSpacing(file);
			return lineSpacing.isPresent() ? lineSpacing.getAsDouble() : null;
		}

		public @Nullable GridParams estimateGridParams(Double lineSpacing) {
			return lineSpacing != null
					? Assemblers.toGridParams(GriddingParams.fromLineSpacing(lineSpacing))
					: null;
		}

		// PNG image of the whole grid of the file, about the width in pixels
		public byte[] getGridImage(int width) {
			SgyFile file = fileService.resolveFile(path);
			return imageService.getGridImage(file, width, null, null);
		}

		// PNG image of the part of the grid in bounds
		public byte[] getGridImage(int width, GeoBounds bounds) {
			Check.notNull(bounds);

			SgyFile file = fileService.resolveFile(path);
			return imageService.getGridImage(file, width,
					new LatLon(bounds.min().latitude(), bounds.min().longitude()),
					new LatLon(bounds.max().latitude(), bounds.max().longitude()));
		}

		public String exportCsv(List<String> seriesNames) throws IOException {
			SgyFile file = fileService.resolveFile(path);
			return csvService.exportCsv(file, seriesNames).toAbsolutePath().toString();
		}

		public void importCsv(String importPath, List<String> seriesNames) throws Exception {
			Check.notEmpty(importPath, "Import path not specified");

			SgyFile file = fileService.resolveFile(path);
			withUndo(file, () -> {
				csvService.importCsv(file, Path.of(importPath), seriesNames);
				return null;
			});
		}

		public GprSummary getGprSummary() {
			TraceFile traceFile = fileService.resolveGprFile(path);
			return Assemblers.toGprSummary(traceFile);
		}

		// mean sample values of the buckets of traceBucketSize x sampleBucketSize samples: a row per bucket
		// of traces, a value per bucket of samples; NaN for a bucket that has no samples
		public double[][] getDecimatedGprSamples(int traceBucketSize, int sampleBucketSize,
				ValueRange traceRange, ValueRange sampleRange) {
			TraceFile traceFile = fileService.resolveGprFile(path);
			return gprService.getDecimatedSamples(traceFile, traceBucketSize, sampleBucketSize,
					traceRange, sampleRange);
		}

		// subtracts the average trace from all the traces, in the calling thread;
		// does nothing when the background is already removed
		public void removeGprBackground() {
			TraceFile traceFile = fileService.resolveGprFile(path);
			if (traceFile.isBackgroundRemoved()) {
				return;
			}
			// pushes the undo frame itself: it needs a snapshot with the traces
			traceFile.removeBackground(undoModel);
			model.publishEvent(new FilterAppliedEvent(Api.this, traceFile,
					com.ugcs.geohammer.model.event.FilterType.BACKGROUND_REMOVAL));
			Tasks.submitOnFxAndAwait(() -> model.publishEvent(
					new WhatChanged(Api.this, WhatChanged.Change.traceValues)));
		}

		public void cropGprSamples(int start, int count) {
			Check.condition(count > 0, "Count must be positive");

			TraceFile traceFile = fileService.resolveGprFile(path);
			Check.indexInBounds(start, traceFile.maxSamples());
			Tasks.submitOnFxAndAwait(() -> traceTransform.cropGprSamples(traceFile, start, count));
		}
	}

	public class SeriesApi {

		private final String path;

		private final String name;

		private SeriesApi(String path, String name) {
			this.path = Check.notEmpty(path);
			this.name = Check.notEmpty(name);
		}

		public String getName() {
			return name;
		}

		public SeriesSummary getSummary() {
			SgyFile file = fileService.resolveFile(path);
			Column column = seriesService.requireColumn(file, name);
			return Assemblers.toSeriesSummary(file, column, isSelected());
		}

		public SeriesStats getStats(ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getStats(file, name, range);
		}

		public SeriesStats getStats() {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getStats(file, name, new ValueRange(0, file.numTraces()));
		}

		public double[] getValues(ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getValues(file, name, range);
		}

		public double[] getValues() {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getValues(file, name, new ValueRange(0, file.numTraces()));
		}

		public double[] getDecimatedValues(int bucketSize, Aggregation aggregation, ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getDecimatedValues(file, name, bucketSize, aggregation, range);
		}

		public double[] getDecimatedValues(int bucketSize, Aggregation aggregation) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getDecimatedValues(file, name, bucketSize, aggregation,
					new ValueRange(0, file.numTraces()));
		}

		public void setValues(double[] values, int start) throws Exception {
			SgyFile file = fileService.resolveFile(path);
			if (values == null || values.length == 0) {
				return;
			}
			withUndo(file, () -> {
				seriesService.setValues(file, name, values, start);
				return null;
			});
		}

		public void setValues(double[] values) throws Exception {
			setValues(values, 0);
		}

		public void select() {
			SgyFile file = fileService.resolveFile(path);
			Tasks.submitOnFxAndAwait(() -> seriesService.selectSeries(file, name));
		}

		// selected in the chart of the file, which may be not the selected file
		public boolean isSelected() {
			SgyFile file = fileService.resolveFile(path);
			return name.equals(seriesService.getSelectedSeriesName(file));
		}

		public void remove() throws Exception {
			SgyFile file = fileService.resolveFile(path);
			withUndo(file, () -> {
				// removes the chart of the series
				Tasks.submitOnFxAndAwait(() -> seriesService.removeSeries(file, name));
				return null;
			});
		}

		public SeriesApi filter(FilterType filterType, int filterParameter) {
			SgyFile file = fileService.resolveFile(path);
			String filteredSeriesName = seriesService.filterSeries(file, name, filterType, filterParameter);
			return new SeriesApi(path, filteredSeriesName);
		}

		public GridSummary buildGrid(GridParams params) {
			Check.notNull(params);

			SgyFile file = fileService.resolveFile(path);
			seriesService.requireColumn(file, name);
			GriddingResult result = griddingService.runGridding(List.of(file), name,
					new GriddingParams(params.cellSize(), params.blankingDistance()));
			Check.condition(result != null, "Gridding produced no grid: the series has no values "
					+ "or the data extent is smaller than the cell size");
			gridLayer.setResult(file, result);
			return Assemblers.toGridSummary(result);
		}

		public GridFilter getGridFilter() {
			SgyFile file = fileService.resolveFile(path);
			GriddingFilter filter = gridLayer.getFilter(file, name);
			if (filter != null) {
				return Assemblers.toGridFilter(filter);
			}
			return getDefaultGridFilter();
		}

		public GridFilter getDefaultGridFilter() {
			SgyFile file = fileService.resolveFile(path);
			SeriesStats seriesStats = seriesService.getStats(file, name,
					new ValueRange(0, file.numTraces()));
			Check.condition(seriesStats.hasValues(), "Series has no numeric values: " + name);
			Range valueRange = new Range(seriesStats.min(), seriesStats.max());
			if (valueRange.getWidth() == 0) {
				// a constant series gets a range of a unit width, as in the gridding tool
				valueRange = valueRange.scaleToWidth(1, 0.5);
			}
			GriddingFilter filter = griddingSettings.loadFilter(file, name, valueRange);
			return Assemblers.toGridFilter(filter);
		}

		public void setGridFilter(GridFilter filter) {
			Check.notNull(filter);
			Check.condition(filter.rangeMin() <= filter.rangeMax(),
					"Range min is greater than range max");

			GriddingFilter griddingFilter = Assemblers.toGriddingFilter(filter);

			SgyFile file = fileService.resolveFile(path);
			seriesService.requireColumn(file, name);
			gridLayer.setFilter(file, name, griddingFilter);
		}
	}

	public class ScriptApi {

		private final String name;

		private ScriptApi(String name) {
			this.name = Check.notEmpty(name);
		}

		private ScriptApi(ScriptMetadata script) {
			this(script.filename());
		}

		public ScriptSchema getSchema() throws IOException {
			ScriptMetadata script = scriptService.requireScript(name);
			return Assemblers.toScriptSchema(script);
		}

		public String getCode() throws IOException {
			ScriptMetadata script = scriptService.requireScript(name);
			return scriptService.getCode(script);
		}

		public ScriptResult run(Map<String, String> parameters, List<String> paths) throws IOException {
			List<SgyFile> files = new ArrayList<>();
			for (String path : Nulls.toEmpty(paths)) {
				files.add(fileService.resolveFile(path));
			}

			ScriptMetadata script = scriptService.requireScript(name);
			Result<String> result = scriptService.runScript(script, parameters, files);
			return Assemblers.toScriptResult(result);
		}
	}
}
