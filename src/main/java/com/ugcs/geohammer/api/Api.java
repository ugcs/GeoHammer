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
import com.ugcs.geohammer.api.service.ApiReferenceService;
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
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.service.survey.SurveySampling;
import com.ugcs.geohammer.service.survey.SurveyService;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import javafx.geometry.Point2D;
import jep.NDArray;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.OptionalDouble;
import java.util.concurrent.Callable;

@ApiDoc("""
		GeoHammer API entry class.

		Python code inside GeoHammer works with the open files through the global `script_context`:

		- `script_context.api()` is the `Api` described here.
		- `script_context.params()` holds the parameters of a stored script by name, `params.get("window")`, and
		  `params.get("source-path")`, the path of the open file the script was started on. It is empty for other
		  code.

		```python
		import numpy as np

		api = script_context.api()
		file = api.getFile("survey.csv")
		series = file.getSeries("TMI")
		values = api.toNdArray(series.getValues())
		residual = values - np.nanmedian(values)
		file.createSeries("TMI_residual", series.getSummary().unit(), residual)
		print(f"{file.getPath()}: {np.count_nonzero(~np.isnan(values))} values")
		```

		**Rules**

		- Methods are called by their Java names: `api.getFile("survey.csv").getSeries("TMI").getStats().mean()`.
		- An attribute of a type is read by calling it as a method: `summary.numValues()`, `line.range().start()`.
		- A list result supports `len`, indexing, iteration and `in`.
		- A `List` argument is a Python list or tuple, a `Map` argument a dict, a `Callable` argument a function
		  without arguments or a lambda: `api.withUndo(path, lambda: clean(file))`.
		- A file is addressed by its file name or absolute path, a series by its name, a script by its file name.
		- A `Line`, a `ValueRange` and mark indices are stale after a call that removes values or renumbers lines:
		  read them again.
		- Records and enums are imported from their Java package: `from com.ugcs.geohammer.api.domain import
		  ValueRange, Aggregation`. A record is created by its constructor with all its attributes in order,
		  `ValueRange(0, 100)`, and is never changed. An enum member is `Aggregation.MEAN`; a string is not accepted
		  in its place, and a returned member is compared as `str(file.getType()) == "CSV"`.
		- A failed call raises a Python exception: `ValueError` for a wrong argument and for a call that the file,
		  the series or the script does not support, `IndexError` for an index or a range outside the data,
		  `OSError` for a file that cannot be read or written, `RuntimeError` for the rest. `str(e)` is the reason.
		- A change is shown in the app at once and marks the file as unsaved. No call saves an open file to disk:
		  read the data through this API, not from the file at `getPath()`.
		- Every call that changes file data adds one undo frame in the app. A frame restores the file as it was
		  before the call, with its values, lines and marks: undoing a crop brings back the marks it removed.
		  Changes of marks, `filter`, `buildGrid` and `setGridFilter` add no undo frame.
		- `getGprSummary`, `getDecimatedGprSamples`, `removeGprBackground` and `cropGprSamples` work only on a GPR
		  file. `createSeries` and `buildGrid` accept a GPR file but make no sense on it.

		**Runs**

		- The code runs inside the app, in the Python 3.14 that comes with GeoHammer.
		- No package comes with it: an imported package is installed before the first run that needs it, numpy
		  (version 2) included.
		- Every run starts with new globals: a name defined in one run is not there in the next.
		- Use `api.withLock` when the code needs exclusive access to files.

		**Arrays**

		- Series values, mark indices and GPR samples are returned as Java arrays (`double[]`, `int[]`,
		  `double[][]`). They support only `len`, indexing and iteration: turn one into a numpy array with
		  `api.toNdArray(array)` before computing on it.
		- An array argument is a Python list of numbers or a numpy array of exactly the right dtype: `float64` for
		  `double[]`, `int32` for `int[]`. Other dtypes are rejected: cast with `array.astype(np.float64)` or
		  `array.astype(np.int32)`. `np.flatnonzero` and `np.where` return `int64`.
		- An empty value and a value that is not a number are read as NaN. Writing NaN clears the value.
		- Text values of a data file, such as dates and times, are NaN in `getValues`: only the CSV of `exportCsv`
		  has them.
		- An image is a PNG file in a `byte[]`, signed bytes that `bytes(image)` rejects:
		  `api.toNdArray(image).tobytes()` gives the `bytes` of the file, to write with `open(path, "wb")` or to
		  open with an image library.""")
@Component
public class Api {

	// zoom at which a crop polygon is projected to screen coordinates
	private static final int CROP_ZOOM = 28;

	// API classes in the order of the reference; the description of the first one opens it
	private static final List<Class<?>> API_CLASSES = List.of(
			Api.class, FileApi.class, SeriesApi.class, ScriptApi.class);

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

	private final ApiReferenceService apiReferenceService;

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
			ApiReferenceService apiReferenceService,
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
		this.apiReferenceService = Check.notNull(apiReferenceService);
		this.eventSender = Check.notNull(eventSender);
		this.eventsFactory = Check.notNull(eventsFactory);
	}

	@ApiDoc("""
			Turns a Java array into a numpy array of the same shape.

			A flat array becomes a 1D array, a `double[][]` a 2D array. The result is a copy: changing it changes
			nothing in the app. The code needs `import numpy`, which installs numpy. Fails when the rows of a
			`double[][]` differ in length.""")
	@ApiParam(name = "data", value = "Java array that the API returned, flat or `double[][]`.")
	@ApiReturn("""
			`numpy.ndarray` of dtype `float64` for `double[]` and `double[][]`, `int32` for `int[]`, `int8` for
			`byte[]`.""")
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

	@ApiDoc("""
			Turns a flat Java array into a 2D numpy array.

			The array holds `numRows * numColumns` numbers, row after row. See `toNdArray(data)`.""")
	public NDArray<Object> toNdArray(Object data, int numRows, int numColumns) {
		Check.notNull(data);
		return new NDArray<>(data, numRows, numColumns);
	}

	@ApiDoc("Builds this reference, in Markdown.")
	public String getApiReference() {
		return apiReferenceService.buildReference(API_CLASSES);
	}

	@ApiDoc("Gets a screenshot of the app window.")
	public byte[] getScreenshot() {
		return Tasks.submitOnFxAndAwait(imageService::getScreenshot);
	}

	@ApiDoc("""
			Runs a task while files are locked.

			Another `withLock` on a locked file waits until the file is free and fails after 30 seconds. Undo frames
			that the task adds to the locked files belong to the origin.""")
	@ApiParam(name = "origin", value = """
			Id that is unique to the caller, such as the id of its session: `undo` undoes only the frames of the
			origin it is given. `None` for no origin.""")
	public <V> V withLock(List<String> paths, @Nullable String origin, Callable<V> task) throws Exception {
		Check.notNull(paths);

		List<SgyFile> files = new ArrayList<>(paths.size());
		for (String path : paths) {
			files.add(fileService.resolveFile(path));
		}
		return SgyFile.withLock(files, origin, task);
	}

	@ApiDoc("""
			Runs a task as one undo frame of a file.

			The frame holds the file as it was before the task and is added when the task is done, above the frames
			of the API calls in the task. When the task fails, the file is restored and no frame is added.""")
	public <V> V withUndo(String path, Callable<V> task) throws Exception {
		return withUndo(fileService.resolveFile(path), task);
	}

	private <V> V withUndo(SgyFile file, Callable<V> task) throws Exception {
		Check.notNull(file);
		Check.notNull(task);

		// the snapshot is the state before the task; its undo frame is pushed after the task is done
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

	@ApiDoc("Lists the files that `undo` would restore.")
	@ApiParam(name = "origin", value = "Origin of the caller, as passed to `withLock`.")
	@ApiReturn("Absolute paths of the files of the last undo frame; empty when it does not belong to the origin.")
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

	@ApiDoc("""
			Undoes the last undo frame when it belongs to an origin.

			Only the last undo frame of the app is checked: nothing is undone when the user or another caller
			changed a file after the origin did. The app keeps a limited number of undo frames.""")
	@ApiParam(name = "origin", value = "Origin of the caller, as passed to `withLock`.")
	@ApiReturn("Absolute paths of the restored files; empty when nothing is undone.")
	public List<String> undo(String origin) {
		Check.notEmpty(origin);

		return Tasks.submitOnFxAndAwait(() -> {
			List<String> paths = listUndoFiles(origin);
			return undoModel.undo(origin) ? paths : List.of();
		});
	}

	@ApiDoc("""
			Lists the semantics, the roles a series may have in a file: the values of `SeriesSummary.semantic`.

			They are `Line`, `Altitude AGL`, `TMI`, `Mark`, `Latitude`, `Longitude` and `Altitude`.""")
	public List<String> listSemantics() {
		return Assemblers.toSemanticsNames(Semantic.values());
	}

	@ApiDoc("""
			Lists the palettes of a grid, the values of `GridFilter.palette`.

			A palette spreads the colors over the range: `linear` evenly, `gaussian` by the normal distribution of the
			values, `histogram` by the quantiles of the values.""")
	public List<String> listPalettes() {
		return Assemblers.toPaletteNames(PaletteType.values());
	}

	@ApiDoc("""
			Lists the color spectrums of a grid, the values of `GridFilter.spectrum`.

			They are `hue`, `vivid_rainbow`, `rainbow`, `diverging_rainbow`, `blue_white_red`, `thermal`, `terrain`,
			`water_depth`, `viridis`, `magma`, `isoluminant` and `grayscale`.""")
	public List<String> listSpectrums() {
		return Assemblers.toSpectrumNames(SpectrumType.values());
	}

	@ApiDoc("Lists the types a script parameter may have, the values of `ScriptParameter.type`.")
	public List<String> listScriptParameterTypes() {
		return Assemblers.toParameterTypeNames(ScriptParameter.ParameterType.values());
	}

	// files

	@ApiDoc("Lists the open files.")
	public List<FileApi> listFiles() {
		List<SgyFile> files = model.getFileManager().getFiles();
		List<FileApi> fileApis = new ArrayList<>(files.size());
		for (SgyFile file : files) {
			fileApis.add(new FileApi(file));
		}
		return fileApis;
	}

	@ApiDoc("""
			Gets an open file.

			A file name that several open files share gets the first of them in `listFiles`. Fails when no open file
			has the name or the path; the message lists the open files.""")
	public FileApi getFile(String path) {
		SgyFile file = fileService.resolveFile(path);
		return new FileApi(file);
	}

	@ApiDoc("Selects an open file in the app and returns it.")
	public FileApi selectFile(String path) {
		FileApi file = getFile(path);
		file.select();
		return file;
	}

	@ApiDoc("Gets the file selected in the app.")
	@ApiReturn("`None` when no file is selected.")
	public @Nullable FileApi getSelectedFile() {
		SgyFile file = fileService.getSelectedFile();
		return file != null ? new FileApi(file) : null;
	}

	@ApiDoc("Tells whether a file is open.")
	@ApiParam(name = "path", value = "Absolute path of the file; a file name alone is not matched.")
	public boolean isFileOpen(String path) {
		if (Strings.isNullOrEmpty(path)) {
			return false;
		}
		return model.getFileManager().getFile(new File(path).getAbsoluteFile()) != null;
	}

	@ApiDoc("""
			Opens a file and selects it.

			Opens without dialogs and waits until the file is open. A file that is already open is only selected, so its
			unsaved changes are kept. Fails when the path is a folder or no file, when the file cannot be read, and when
			a CSV file matches no template: the user makes the template by opening the file in the app. Fails also when
			the file is still opening after 2 minutes; the opening goes on then, see `isFileOpen`.""")
	@ApiParam(name = "path", value = "Absolute path of the file.")
	public FileApi openFile(String path) throws IOException {
		SgyFile file = fileService.openFile(path);
		return new FileApi(file);
	}

	@ApiDoc("Lists the stored scripts.")
	public List<ScriptApi> listScripts() throws IOException {
		List<ScriptMetadata> scripts = scriptService.listScripts();
		List<ScriptApi> scriptApis = new ArrayList<>(scripts.size());
		for (ScriptMetadata script : scripts) {
			scriptApis.add(new ScriptApi(script));
		}
		return scriptApis;
	}

	@ApiDoc("""
			Gets a stored script.

			Fails when no script has the name; the message lists the scripts.""")
	@ApiParam(name = "scriptName", value = "File name of the script, with or without `.py`.")
	public ScriptApi getScript(String scriptName) throws IOException {
		ScriptMetadata script = scriptService.requireScript(scriptName);
		return new ScriptApi(script);
	}

	@ApiDoc("""
			Writes a script to the user scripts folder and returns it.

			The script is listed in the Scripts tool of the app. Set `embedded` of the schema to `True`. Fails when
			the script exists and `overwrite` is `False`, when the code is empty, and for a parameter that
			`ScriptParameter` does not allow.""")
	public ScriptApi createScript(ScriptSchema schema, String code, boolean overwrite) throws IOException {
		Check.notNull(schema);

		ScriptMetadata script = scriptService.createScript(
				Assemblers.fromScriptSchema(schema), code, overwrite);
		eventSender.send(eventsFactory.createMcpScriptCreatedEvent(script.filename()));
		return new ScriptApi(script);
	}

	@ApiDoc("""
			Runs Python code that is not a stored script.

			Failed code does not fail the call: the result holds the error, and the changes of the code are kept.
			Fails when the code is empty and when the user cancels the run.""")
	public ScriptResult runScriptCode(String code) {
		Result<String> result = scriptService.runScriptCode(code);
		return Assemblers.toScriptResult(result);
	}

	@ApiDoc("""
			An open file.

			A call fails when the file is no longer open.""")
	public class FileApi {

		private final String path;

		private FileApi(String path) {
			this.path = Check.notEmpty(path);
		}

		private FileApi(SgyFile file) {
			this(fileService.getPath(file));
		}

		@ApiDoc("Gets the absolute path of the file.")
		public String getPath() {
			return path;
		}

		@ApiDoc("Gets the type of the file.")
		public FileType getType() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toFileType(file);
		}

		@ApiDoc("Reads the summary of the file.")
		public FileSummary getSummary() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toFileSummary(file, isSelected());
		}

		@ApiDoc("Measures how often the file has values and positions in time.")
		@ApiReturn("`None` for a file without timestamps.")
		public @Nullable FileSampling getSampling() {
			SgyFile file = fileService.resolveFile(path);
			SurveySampling surveySampling = surveyService.getSampling(file);
			return Assemblers.toFileSampling(surveySampling);
		}

		@ApiDoc("Gets the warnings of the CSV parser as text.")
		@ApiReturn("Empty when there are no warnings or the file is not a CSV file.")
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

		@ApiDoc("""
				Makes a range of all values of the file.

				See `getValueRange(start, count)`.""")
		public ValueRange getValueRange() {
			SgyFile file = fileService.resolveFile(path);
			return new ValueRange(0, file.numTraces());
		}

		@ApiDoc("Makes a range of a part of the values of the file.")
		@ApiParam(name = "start", value = "Index of the first value, clamped to the file.")
		@ApiParam(name = "count", value = "Number of values, clamped to the values from `start` on.")
		public ValueRange getValueRange(int start, int count) {
			SgyFile file = fileService.resolveFile(path);
			int numValues = file.numTraces();
			start = Math.clamp(start, 0, numValues);
			count = Math.clamp(count, 0, numValues - start);
			return new ValueRange(start, start + count);
		}

		@ApiDoc("Selects the file in the app and scrolls to its chart.")
		public void select() {
			SgyFile file = fileService.resolveFile(path);
			Tasks.submitOnFxAndAwait(() -> fileService.selectFile(file));
		}

		@ApiDoc("Tells whether the file is selected in the app.")
		public boolean isSelected() {
			SgyFile file = fileService.resolveFile(path);
			return file.equals(fileService.getSelectedFile());
		}

		@ApiDoc("Gets an image of the chart of the file as it is shown.")
		public byte[] getChartImage() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> imageService.getChartImage(file));
		}

		@ApiDoc("""
				Lists the survey lines of the file, in file order.

				The line indices are those of the file: they need not start at 0 or follow one another. Of an index
				that comes back later in the file only the last run is listed. A file whose values have no line
				index is one line of index 0.""")
		public List<Line> listLines() {
			SgyFile file = fileService.resolveFile(path);
			NavigableMap<Integer, IndexRange> ranges = file.getLineRanges();
			List<Line> lines = new ArrayList<>(ranges.size());
			for (Map.Entry<Integer, IndexRange> entry : ranges.entrySet()) {
				lines.add(Assemblers.toLine(entry.getKey(), entry.getValue()));
			}
			return lines;
		}

		@ApiDoc("""
				Gets a survey line.

				Fails when the file has no such line; the message lists the line indices.""")
		public Line getLine(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			NavigableMap<Integer, IndexRange> ranges = file.getLineRanges();
			IndexRange range = ranges.get(lineIndex);
			Check.condition(range != null, "Line not found: " + lineIndex
					+ "; file lines: " + ranges.keySet());
			return Assemblers.toLine(lineIndex, range);
		}

		@ApiDoc("""
				Splits a survey line in two at a value.

				The new line gets the next line index, and the indices of the lines after it grow by one. Fails
				when the value already starts a line and for a file without a Line series.""")
		@ApiParam(name = "valueIndex", value = "Index of the value that starts the new line.")
		public void splitLine(int valueIndex) {
			SgyFile file = fileService.resolveFile(path);
			Check.indexInBounds(valueIndex, file.numTraces());
			ColumnSchema schema = GeoData.getSchema(file.getGeoData());
			Check.condition(schema != null && schema.getHeaderBySemantic(Semantic.LINE.getName()) != null,
					"File has no line column");
			Check.condition(!traceTransform.isStartOfLine(file, valueIndex),
					"Value " + valueIndex + " is already a start of a line");
			Tasks.submitOnFxAndAwait(() -> traceTransform.splitLine(file, valueIndex));
		}

		@ApiDoc("""
				Merges a survey line with the line after it.

				The merged line keeps the index of the first one, and the lines after it are numbered on from it.
				Fails for the last line.""")
		@ApiParam(name = "lineIndex", value = "Index of the first of the two lines.")
		public void mergeLineWithNext(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			Line line = getLine(lineIndex);
			Check.condition(traceTransform.hasNextLine(file, line.range().start()),
					"Line " + lineIndex + " has no following line to merge with");
			Tasks.submitOnFxAndAwait(() -> traceTransform.mergeLineWithNext(file, line.range().start()));
		}

		@ApiDoc("""
				Removes a survey line with its values.

				The marks of the removed values are removed. The indices of the later lines go down by one, the later
				value indices by the number of removed values.""")
		public void removeLine(int lineIndex) {
			SgyFile file = fileService.resolveFile(path);
			Line line = getLine(lineIndex);
			Tasks.submitOnFxAndAwait(() -> traceTransform.removeLine(file, line.index()));
		}

		@ApiDoc("""
				Keeps the values inside a polygon and removes the rest.

				The kept parts become the lines of the file, numbered from 0: a line that leaves the polygon and
				comes back becomes two lines. The marks of the removed values are removed.""")
		@ApiParam(name = "polygon", value = "Vertices of the polygon in order, at least 3.")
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

		@ApiDoc("""
				Keeps the values of ranges and removes the rest.

				Each range becomes a line, numbered from 0 in the order of the ranges. The marks of the removed
				values are removed. Fails for a file without a Line series.""")
		@ApiParam(name = "ranges", value = "Ranges to keep: not empty, ascending, without overlaps.")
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

		@ApiDoc("Reads the value indices of the marks, ascending.")
		public int[] getMarks() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.getMarks(file));
		}

		@ApiDoc("Places a mark at a value.")
		@ApiReturn("`False` when the value already has a mark or the index is outside the file.")
		public boolean addMark(int valueIndex) {
			return addMarks(new int[] { valueIndex }) > 0;
		}

		@ApiDoc("""
				Places marks at values.

				An index that already has a mark or is outside the file is skipped.""")
		@ApiReturn("Number of placed marks.")
		public int addMarks(int[] valueIndices) {
			Check.notNull(valueIndices);

			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.addMarks(file, valueIndices));
		}

		@ApiDoc("Removes the mark of a value.")
		@ApiReturn("`False` when the value has no mark.")
		public boolean removeMark(int valueIndex) {
			return removeMarks(new int[] { valueIndex }) > 0;
		}

		@ApiDoc("""
				Removes the marks of values.

				An index without a mark is skipped.""")
		@ApiReturn("Number of removed marks.")
		public int removeMarks(int[] valueIndices) {
			Check.notNull(valueIndices);

			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.removeMarks(file, valueIndices));
		}

		@ApiDoc("Removes all marks of the file.")
		@ApiReturn("Number of removed marks.")
		public int removeAllMarks() {
			SgyFile file = fileService.resolveFile(path);
			return Tasks.submitOnFxAndAwait(() -> markService.removeMarks(file, null));
		}

		@ApiDoc("""
				Lists the series of the file.

				A GPR file has the read-only series of its traces: `Line`, `Latitude` and `Longitude`.""")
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

		@ApiDoc("""
				Gets a series of the file by its name.

				Fails when the file has no such series.""")
		public SeriesApi getSeries(String seriesName) {
			SgyFile file = fileService.resolveFile(path);
			Column column = seriesService.requireColumn(file, seriesName);
			return new SeriesApi(path, column.getHeader());
		}

		@ApiDoc("Gets the series selected in the chart of the file.")
		@ApiReturn("`None` when no series is selected.")
		public @Nullable SeriesApi getSelectedSeries() {
			SgyFile file = fileService.resolveFile(path);
			String seriesName = seriesService.getSelectedSeriesName(file);
			return seriesName != null ? new SeriesApi(path, seriesName) : null;
		}

		@ApiDoc("""
				Creates a series in the file and returns it.

				The series is shown in the chart. Fails when the name is empty, when the series exists, and for
				more values than the file has.""")
		@ApiParam(name = "unit", value = "Unit of the values; `None` for no unit.")
		@ApiParam(name = "values", value = """
				Values to write from index 0, NaN for an empty value; the values of the file past them stay empty.
				`None` for a series without values.""")
		public SeriesApi createSeries(String seriesName, @Nullable String unit, double @Nullable [] values)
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

		@ApiDoc("""
				Reads the summary of the grid of the file.

				The cell values of a grid cannot be read.""")
		@ApiReturn("`None` when no grid is built.")
		public @Nullable GridSummary getGridSummary() {
			SgyFile file = fileService.resolveFile(path);
			return Assemblers.toGridSummary(gridLayer.getResult(file));
		}

		@ApiDoc("""
				Estimates the distance between the survey lines.

				The distance is measured on the geometry of the track, not taken from the lines of the file.""")
		@ApiReturn("Distance in meters; `None` when the track has no parallel lines.")
		public @Nullable Double estimateLineSpacing() {
			SgyFile file = fileService.resolveFile(path);
			OptionalDouble lineSpacing = surveyService.estimateLineSpacing(file);
			return lineSpacing.isPresent() ? lineSpacing.getAsDouble() : null;
		}

		@ApiDoc("Derives gridding parameters from a line spacing.")
		@ApiParam(name = "lineSpacing", value = """
				Distance between the survey lines in meters, above 0, as `estimateLineSpacing` gives it; `None`
				gives `None`.""")
		public @Nullable GridParams estimateGridParams(@Nullable Double lineSpacing) {
			return lineSpacing != null
					? Assemblers.toGridParams(GriddingParams.fromLineSpacing(lineSpacing))
					: null;
		}

		@ApiDoc("""
				Draws the whole grid of the file.

				See `getGridImage(width, bounds)`.""")
		public byte[] getGridImage(int width) {
			SgyFile file = fileService.resolveFile(path);
			return imageService.getGridImage(file, width, null, null);
		}

		@ApiDoc("""
				Draws a part of the grid of the file.

				Fails when the file has no grid and when the bounds are outside the grid. Fails also while the grid
				is prepared for drawing, in the background after `buildGrid` and `setGridFilter` return.""")
		@ApiParam(name = "width", value = """
				Width of the image in pixels, clamped to the range from 200 to 2000.""")
		@ApiParam(name = "bounds", value = "Part of the map to draw, clamped to `GridSummary.bounds`.")
		public byte[] getGridImage(int width, GeoBounds bounds) {
			Check.notNull(bounds);

			SgyFile file = fileService.resolveFile(path);
			return imageService.getGridImage(file, width,
					new LatLon(bounds.min().latitude(), bounds.min().longitude()),
					new LatLon(bounds.max().latitude(), bounds.max().longitude()));
		}

		@ApiDoc("""
				Writes the values of the file to a temporary CSV file.

				The CSV has a header and one row per value in file order, with the unsaved changes and the created
				series. Cells are separated by commas: a number is written with a point as the decimal separator, an
				empty value is an empty cell, and a cell with a comma, a quote or a line break is quoted. The Mark
				series holds 1 for a marked value and 0 for any other. The temporary file is not removed. Fails for a
				GPR file and for a series name the file does not have.""")
		@ApiParam(name = "seriesNames", value = """
				Names of the series to write, in the order of the columns; `None` for every series.""")
		@ApiReturn("Absolute path of the CSV file.")
		public String exportCsv(@Nullable List<String> seriesNames) throws IOException {
			SgyFile file = fileService.resolveFile(path);
			return csvService.exportCsv(file, seriesNames).toAbsolutePath().toString();
		}

		@ApiDoc("""
				Loads columns of a CSV file into the series of the file.

				The CSV has the format of `exportCsv`: a header and exactly one row per value of the file, in file
				order. Row N goes to value index N; rows are not matched by an index or by coordinates. A column is
				matched to a series by its header: a matched series is overwritten, a read-only one included, and an
				unknown header creates a series. A cell holds a number or text; an empty cell is an empty value. Loading
				the Mark series replaces the marks: a number other than 0 is a mark. Fails for a GPR file, for a header
				that is blank, repeated or not in the CSV, for a row with another number of cells, and when the number
				of rows differs from the number of values. A failed call leaves the file unchanged.""")
		@ApiParam(name = "seriesNames", value = "Headers of the columns to load; `None` for every column.")
		public void importCsv(String importPath, @Nullable List<String> seriesNames) throws Exception {
			Check.notEmpty(importPath, "Import path not specified");

			SgyFile file = fileService.resolveFile(path);
			withUndo(file, () -> {
				csvService.importCsv(file, Path.of(importPath), seriesNames);
				return null;
			});
		}

		@ApiDoc("Reads the summary of the GPR file.")
		public GprSummary getGprSummary() {
			TraceFile traceFile = fileService.resolveGprFile(path);
			return Assemblers.toGprSummary(traceFile);
		}

		@ApiDoc("""
				Reads the samples of the GPR file averaged over buckets.

				A bucket is `traceBucketSize` x `sampleBucketSize` samples; bucket sizes of 1 give the samples as
				they are.""")
		@ApiParam(name = "traceBucketSize", value = "Number of traces in a bucket, above 0.")
		@ApiParam(name = "sampleBucketSize", value = "Number of samples of a trace in a bucket, above 0.")
		@ApiParam(name = "sampleRange", value = "Samples to read in every trace, as a range of sample indices.")
		@ApiReturn("""
				Mean sample of every bucket; NaN for a bucket without samples. Row i covers `traceBucketSize`
				traces from trace `traceRange.start + i * traceBucketSize`, and value j of a row `sampleBucketSize`
				samples from sample `sampleRange.start + j * sampleBucketSize`.""")
		public double[][] getDecimatedGprSamples(int traceBucketSize, int sampleBucketSize,
				ValueRange traceRange, ValueRange sampleRange) {
			TraceFile traceFile = fileService.resolveGprFile(path);
			return gprService.getDecimatedSamples(traceFile, traceBucketSize, sampleBucketSize,
					traceRange, sampleRange);
		}

		@ApiDoc("""
				Subtracts the average trace from every trace.

				Does nothing when the background is already removed, see `GprSummary.backgroundRemoved`.""")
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

		@ApiDoc("Keeps a range of samples of every trace and removes the rest.")
		@ApiParam(name = "start", value = "Index of the first sample to keep, among the samples the traces have now.")
		@ApiParam(name = "count", value = "Number of samples to keep, above 0; `start + count` is within the samples.")
		public void cropGprSamples(int start, int count) {
			Check.condition(count > 0, "Count must be positive");

			TraceFile traceFile = fileService.resolveGprFile(path);
			Check.indexInBounds(start, traceFile.maxSamples());
			Tasks.submitOnFxAndAwait(() -> traceTransform.cropGprSamples(traceFile, start, count));
		}
	}

	@ApiDoc("""
			A series of an open file.

			A call fails when the file is no longer open or has no such series.""")
	public class SeriesApi {

		private final String path;

		private final String name;

		private SeriesApi(String path, String name) {
			this.path = Check.notEmpty(path);
			this.name = Check.notEmpty(name);
		}

		@ApiDoc("Gets the name of the series.")
		public String getName() {
			return name;
		}

		@ApiDoc("Reads the summary of the series.")
		public SeriesSummary getSummary() {
			SgyFile file = fileService.resolveFile(path);
			Column column = seriesService.requireColumn(file, name);
			return Assemblers.toSeriesSummary(file, column, isSelected());
		}

		@ApiDoc("Computes statistics over the numbers of the series in a range of values.")
		public SeriesStats getStats(ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getStats(file, name, range);
		}

		@ApiDoc("""
				Computes statistics over all numbers of the series.

				See `getStats(range)`.""")
		public SeriesStats getStats() {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getStats(file, name, new ValueRange(0, file.numTraces()));
		}

		@ApiDoc("Reads the values of the series in a range of values.")
		public double[] getValues(ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getValues(file, name, range);
		}

		@ApiDoc("""
				Reads all values of the series.

				See `getValues(range)`.""")
		public double[] getValues() {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getValues(file, name, new ValueRange(0, file.numTraces()));
		}

		@ApiDoc("Reads the values of the series in a range of values, aggregated over buckets.")
		@ApiParam(name = "bucketSize", value = "Number of consecutive values in a bucket, above 0.")
		@ApiReturn("""
				A value per bucket; NaN for a bucket without numbers. Bucket i covers `bucketSize` values from
				value index `range.start + i * bucketSize`.""")
		public double[] getDecimatedValues(int bucketSize, Aggregation aggregation, ValueRange range) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getDecimatedValues(file, name, bucketSize, aggregation, range);
		}

		@ApiDoc("""
				Reads all values of the series, aggregated over buckets.

				See `getDecimatedValues(bucketSize, aggregation, range)`.""")
		public double[] getDecimatedValues(int bucketSize, Aggregation aggregation) {
			SgyFile file = fileService.resolveFile(path);
			return seriesService.getDecimatedValues(file, name, bucketSize, aggregation,
					new ValueRange(0, file.numTraces()));
		}

		@ApiDoc("""
				Writes values to the series.

				The other values of the series stay as they are. Fails for a read-only series and when the values do not
				fit between `start` and the end of the file.""")
		@ApiParam(name = "values", value = "Values to write, NaN to clear a value; an empty array writes nothing.")
		@ApiParam(name = "start", value = "Index of the value that gets the first of the values.")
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

		@ApiDoc("""
				Writes values to the series from its first value on.

				See `setValues(values, start)`.""")
		public void setValues(double[] values) throws Exception {
			setValues(values, 0);
		}

		@ApiDoc("""
				Selects the series in the chart of the file and scrolls to it.

				Fails when the series has no chart: a series that is not visible, see `SeriesSummary.visible`, and any
				series of a GPR file.""")
		public void select() {
			SgyFile file = fileService.resolveFile(path);
			Tasks.submitOnFxAndAwait(() -> seriesService.selectSeries(file, name));
		}

		@ApiDoc("Tells whether the series is selected in the chart of its file.")
		public boolean isSelected() {
			SgyFile file = fileService.resolveFile(path);
			return name.equals(seriesService.getSelectedSeriesName(file));
		}

		@ApiDoc("""
				Removes the series with its values.

				Fails for a read-only series and for a GPR file.""")
		public void remove() throws Exception {
			SgyFile file = fileService.resolveFile(path);
			withUndo(file, () -> {
				// removes the chart of the series
				Tasks.submitOnFxAndAwait(() -> seriesService.removeSeries(file, name));
				return null;
			});
		}

		@ApiDoc("""
				Filters the series into a new series and returns it.

				The result is named after this series with the suffix of the filter (`_LPF` for `LOW_PASS`, `_LAG`
				for `TIME_LAG`, `_RM` for `RUNNING_MEDIAN`) and replaces a series of that name; this series is not
				changed. Every survey line is filtered independently. A filter of its own result starts from the
				source again: `LOW_PASS` of `TMI_LPF` filters `TMI` and replaces `TMI_LPF`, so a filter is never
				applied twice. A filter of the result of another filter is applied on top of it: `RUNNING_MEDIAN` of
				`TMI_LPF` gives `TMI_LPF_RM`. Adds no undo frame: remove the result series to reverse the filter.
				Fails when the parameter does not fit the filter and when the filtered series has no chart, see
				`select`.""")
		@ApiParam(name = "filterParameter", value = """
				A number of values, whose meaning depends on the filter:
				- `LOW_PASS`: the filter length, 0 or more; a length up to 1 changes nothing.
				- `TIME_LAG`: the shift N, which may be negative: `result[i] = source[i + N]`. A positive N moves the
				  values towards the start of the file, earlier in time, a negative N later.
				- `RUNNING_MEDIAN`: the window size, above 0.""")
		public SeriesApi filter(FilterType filterType, int filterParameter) {
			SgyFile file = fileService.resolveFile(path);
			String filteredSeriesName = seriesService.filterSeries(file, name, filterType, filterParameter);
			return new SeriesApi(path, filteredSeriesName);
		}

		@ApiDoc("""
				Builds the grid of the series and shows it on the map.

				The grid replaces the grid the file had. The call waits for the grid; `getGridImage` may still fail
				for a moment after it, see there. Adds no undo frame. Fails for a grid above 50 million cells (use a
				larger cell size), for a series without values and for a data extent below the cell size.""")
		@ApiParam(name = "params", value = "Cell size and blanking distance, as `estimateGridParams` gives them.")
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

		@ApiDoc("Reads the display options of the grid of the series.")
		@ApiReturn("The default options when none are set.")
		public GridFilter getGridFilter() {
			SgyFile file = fileService.resolveFile(path);
			GriddingFilter filter = gridLayer.getFilter(file, name);
			if (filter != null) {
				return Assemblers.toGridFilter(filter);
			}
			return getDefaultGridFilter();
		}

		@ApiDoc("""
				Makes the default display options of the grid of the series.

				The color scale spans the values of the series, unless a range is saved for the series in the app.
				Fails for a series without numbers.""")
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

		@ApiDoc("""
				Sets the display options of the grid of the series.

				The grid is drawn again, not built again. Adds no undo frame. Fails when `rangeMin` is above
				`rangeMax`.""")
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

	@ApiDoc("""
			A stored script.

			A call fails when the script is no longer stored. An embedded script (`ScriptSchema.embedded`) runs
			inside the app as the code of `runScriptCode` does, once for every file it is run on.""")
	public class ScriptApi {

		private final String name;

		private ScriptApi(String name) {
			this.name = Check.notEmpty(name);
		}

		private ScriptApi(ScriptMetadata script) {
			this(script.filename());
		}

		@ApiDoc("Reads the schema of the script.")
		public ScriptSchema getSchema() throws IOException {
			ScriptMetadata script = scriptService.requireScript(name);
			return Assemblers.toScriptSchema(script);
		}

		@ApiDoc("Reads the Python source of the script.")
		public String getCode() throws IOException {
			ScriptMetadata script = scriptService.requireScript(name);
			return scriptService.getCode(script);
		}

		@ApiDoc("""
				Runs the script on open files.

				The script is run on the files one after another and the call waits for the runs. The changing calls
				of the script add their own undo frames; a script of the legacy format adds one frame per changed
				file. A failed script does not fail the call: the result holds the error, and the files after the
				failed one are not processed. Fails before the first run when the script does not apply to the
				template of a file, a required parameter is missing, a value does not fit its type, or a parameter
				that GeoHammer sets itself is passed. Fails also when the user cancels a run.""")
		@ApiParam(name = "parameters", value = """
				Values by parameter name, every value as text: `{"window": "5"}`; `None` for none.""")
		@ApiParam(name = "paths", value = """
				Open files to run the script on; with `None` or no paths the script is not run.""")
		public ScriptResult run(@Nullable Map<String, String> parameters, @Nullable List<String> paths)
				throws IOException {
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
