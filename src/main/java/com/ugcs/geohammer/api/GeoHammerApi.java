package com.ugcs.geohammer.api;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import com.ugcs.geohammer.chart.Chart;
import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.csv.parser.WriterFactory;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.FileManager;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.SelectedTrace;
import com.ugcs.geohammer.model.Semantic;
import com.ugcs.geohammer.model.TraceKey;
import com.ugcs.geohammer.model.element.BaseObject;
import com.ugcs.geohammer.model.element.FoundPlace;
import com.ugcs.geohammer.model.element.PositionalObject;
import com.ugcs.geohammer.model.template.Template;
import com.ugcs.geohammer.util.AuxElements;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Nulls;
import javafx.application.Platform;
import jep.NDArray;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
public class GeoHammerApi {

	private final FileManager fileManager;

	private final Model model;

	public GeoHammerApi(FileManager fileManager, Model model) {
		this.fileManager = fileManager;
		this.model = model;
	}

	public List<SeriesDescription> getSeries(String path) {
		ColumnSchema schema = getSchema(findFile(path));
		List<SeriesDescription> series = new ArrayList<>(schema.numColumns());
		for (Column column : schema) {
			series.add(new SeriesDescription(column.getHeader(), column.getUnit(), column.getSemantic()));
		}
		return series;
	}

	public NDArray<double[]> readSeriesValues(String path, IndexRange rowRange, String header) {
		SgyFile sgyFile = findFile(path);
		int index = getSeriesIndex(sgyFile, header);
		List<GeoData> rows = getRows(sgyFile, rowRange);
		double[] values = new double[rows.size()];
		for (int i = 0; i < values.length; i++) {
			Number number = rows.get(i).getNumber(index);
			values[i] = number != null ? number.doubleValue() : Double.NaN;
		}
		return new NDArray<>(values);
	}

	public NDArray<int[]> readLineIndexes(String path, IndexRange rowRange) {
		List<GeoData> rows = getRows(findFile(path), rowRange);
		int[] lines = new int[rows.size()];
		for (int i = 0; i < lines.length; i++) {
			lines[i] = rows.get(i).getLineOrDefault(0);
		}
		return new NDArray<>(lines);
	}

	public NDArray<int[]> readMarks(String path, IndexRange rowRange) {
		SgyFile sgyFile = findFile(path);
		checkRowRange(sgyFile, rowRange);
		BitSet marks = new BitSet(rowRange.size());
		for (BaseObject element : sgyFile.getAuxElements()) {
			if (element instanceof FoundPlace mark && rowRange.contains(mark.getTraceIndex())) {
				marks.set(mark.getTraceIndex() - rowRange.from());
			}
		}
		return new NDArray<>(marks.stream().toArray());
	}

	public NDArray<double[]> readTimestamps(String path, IndexRange rowRange) {
		List<GeoData> rows = getRows(findFile(path), rowRange);
		double[] timestamps = new double[rows.size()];
		for (int i = 0; i < timestamps.length; i++) {
			Long timestamp = rows.get(i).getTimestamp();
			timestamps[i] = timestamp != null ? timestamp : Double.NaN;
		}
		return new NDArray<>(timestamps);
	}

	public void addSeries(String path, String header, @Nullable String unit) {
		Check.notEmpty(header);
		SgyFile sgyFile = findFile(path);
		Column column = getSchema(sgyFile).getColumn(header);
		if (column == null) {
			column = Check.notNull(GeoData.addColumn(sgyFile.getGeoData(), new Column(header)));
			column.setDisplay(true);
		} else if (unit == null || unit.equals(column.getUnit())) {
			return;
		}
		if (unit != null) {
			column.setUnit(unit);
		}
		sgyFile.setUnsaved(true);
	}

	public void writeSeriesValues(String path, IndexRange rowRange, String header, NDArray<?> values) {
		SgyFile sgyFile = findFile(path);
		int index = getSeriesIndex(sgyFile, header);
		List<GeoData> rows = getRows(sgyFile, rowRange);
		double[] numbers = toDoubles(values, "Values of series " + header);
		if (numbers.length != rows.size()) {
			throw new IllegalArgumentException("Series " + header + " has " + numbers.length
					+ " values, expected " + rows.size());
		}
		for (int i = 0; i < numbers.length; i++) {
			double value = numbers[i];
			rows.get(i).setValue(index, Double.isNaN(value) ? null : value);
		}
		sgyFile.setUnsaved(true);
	}

	public void writeMarks(String path, IndexRange rowRange, NDArray<?> indices) {
		SgyFile sgyFile = findFile(path);
		checkRowRange(sgyFile, rowRange);
		int[] marks = toRowIndices(indices, rowRange);
		List<BaseObject> elements = new ArrayList<>(sgyFile.getAuxElements().size() + marks.length);
		for (BaseObject element : sgyFile.getAuxElements()) {
			if (element instanceof FoundPlace mark && rowRange.contains(mark.getTraceIndex())) {
				continue;
			}
			elements.add(element);
		}
		for (int index : marks) {
			elements.add(new FoundPlace(new TraceKey(sgyFile, rowRange.from() + index), model));
		}
		sgyFile.setAuxElements(elements);
		sgyFile.setUnsaved(true);
	}

	public void removeRows(String path, IndexRange rowRange, NDArray<?> indices) throws InterruptedException {
		SgyFile sgyFile = findFile(path);
		checkRowRange(sgyFile, rowRange);
		int[] removed = toRowIndices(indices, rowRange);
		if (removed.length == 0) {
			return;
		}
		if (removed.length == sgyFile.getGeoData().size()) {
			throw new IllegalArgumentException("All rows of the file cannot be removed");
		}
		BitSet removedRows = new BitSet(sgyFile.getGeoData().size());
		for (int index : removed) {
			removedRows.set(rowRange.from() + index);
		}
		// charts read the rows on the FX thread
		runInFxThread(() -> {
			removeRows(sgyFile, removedRows);
			model.reload(sgyFile);
		});
	}

	public void saveRows(String path, IndexRange rowRange, NDArray<?> indices, String targetPath) throws IOException {
		SgyFile sgyFile = findFile(path);
		if (!(sgyFile instanceof CsvFile csvFile)) {
			throw new IllegalArgumentException("Rows can be saved only from CSV files");
		}
		checkRowRange(sgyFile, rowRange);
		int[] saved = toRowIndices(indices, rowRange);
		File target = getTargetFile(targetPath, sgyFile);
		Template template = Check.notNull(csvFile.getTemplate(), "File has no template");

		Set<Integer> marks = new HashSet<>();
		for (BaseObject element : sgyFile.getAuxElements()) {
			if (element instanceof FoundPlace mark) {
				marks.add(mark.getTraceIndex());
			}
		}
		boolean hasMarkSeries = getSchema(sgyFile).getHeaderBySemantic(Semantic.MARK.getName()) != null;
		List<GeoData> fileRows = sgyFile.getGeoData();
		List<GeoData> rows = new ArrayList<>(saved.length);
		for (int index : saved) {
			int fileIndex = rowRange.from() + index;
			GeoData fileRow = fileRows.get(fileIndex);
			GeoData row = new GeoData(fileRow.getSchema(), fileRow);
			if (hasMarkSeries) {
				row.setMark(marks.contains(fileIndex));
			}
			rows.add(row);
		}
		CsvFile copy = csvFile.copy();
		copy.setGeoData(rows);
		WriterFactory.createWriter(template).write(copy, target);
	}

	private void removeRows(SgyFile sgyFile, BitSet removedRows) {
		Chart chart = model.getChart(sgyFile);
		SelectedTrace selectedTrace = chart != null ? model.getSelectedTrace(chart) : null;
		TraceKey selectedTraceKey = selectedTrace != null ? selectedTrace.trace() : null;

		List<GeoData> rows = sgyFile.getGeoData();
		Map<Integer, List<PositionalObject>> elements = AuxElements.getPositionalElements(sgyFile.getAuxElements());
		Set<PositionalObject> toRemove = new HashSet<>();
		NavigableSet<Integer> emptiedLines = findEmptiedLines(rows, removedRows);
		int numRemoved = 0;
		for (int i = 0; i < rows.size(); i++) {
			GeoData row = rows.get(i);
			if (removedRows.get(i)) {
				numRemoved++;
				toRemove.addAll(Nulls.toEmpty(elements.get(i)));
				if (selectedTraceKey != null && selectedTraceKey.getIndex() == i) {
					model.clearSelectedTrace(chart);
				}
				continue;
			}
			Integer line = row.getLine();
			if (line != null && !emptiedLines.isEmpty()) {
				row.setLine(line - emptiedLines.headSet(line).size());
			}
			if (numRemoved > 0) {
				rows.set(i - numRemoved, row);
				for (PositionalObject element : Nulls.toEmpty(elements.get(i))) {
					element.offset(-numRemoved);
				}
				if (selectedTraceKey != null && selectedTraceKey.getIndex() == i) {
					selectedTraceKey.offset(-numRemoved);
				}
			}
		}
		rows.subList(rows.size() - numRemoved, rows.size()).clear();
		sgyFile.getAuxElements().removeAll(toRemove);
		sgyFile.setUnsaved(true);
	}

	private SgyFile findFile(String path) {
		Check.notEmpty(path);
		for (SgyFile sgyFile : fileManager.getFiles()) {
			File file = sgyFile.getFile();
			if (file != null && file.getAbsolutePath().equals(path)) {
				return sgyFile;
			}
		}
		throw new IllegalArgumentException("File is not open: " + path);
	}

	private static void checkRowRange(SgyFile sgyFile, IndexRange rowRange) {
		Check.notNull(rowRange);
		Check.condition(rowRange.to() <= sgyFile.getGeoData().size(), "Row range exceeds the file");
	}

	private static List<GeoData> getRows(SgyFile sgyFile, IndexRange rowRange) {
		checkRowRange(sgyFile, rowRange);
		return sgyFile.getGeoData().subList(rowRange.from(), rowRange.to());
	}

	private static ColumnSchema getSchema(SgyFile sgyFile) {
		return Check.notNull(GeoData.getSchema(sgyFile.getGeoData()), "File has no data");
	}

	private static int getSeriesIndex(SgyFile sgyFile, String header) {
		int index = getSchema(sgyFile).getColumnIndex(header);
		if (index < 0) {
			throw new IllegalArgumentException("Series not found: " + header);
		}
		return index;
	}

	private static Object getOneDimensionalData(NDArray<?> array, String subject) {
		Check.notNull(array, subject + " are missing");
		if (array.getDimensions().length != 1) {
			throw new IllegalArgumentException(subject + " must be a one-dimensional array");
		}
		return array.getData();
	}

	private static double[] toDoubles(NDArray<?> array, String subject) {
		Object data = getOneDimensionalData(array, subject);
		if (data instanceof double[] values) {
			return values;
		}
		double[] values = new double[Array.getLength(data)];
		for (int i = 0; i < values.length; i++) {
			values[i] = switch (data) {
				case float[] a -> a[i];
				case long[] a -> a[i];
				case int[] a -> a[i];
				case short[] a -> a[i];
				case byte[] a -> a[i];
				case boolean[] a -> a[i] ? 1 : 0;
				default -> throw new IllegalArgumentException(subject + " must be numbers");
			};
		}
		return values;
	}

	private static int[] toRowIndices(NDArray<?> array, IndexRange rowRange) {
		Object data = getOneDimensionalData(array, "Row indices");
		int[] indices = new int[Array.getLength(data)];
		for (int i = 0; i < indices.length; i++) {
			long index = switch (data) {
				case long[] a -> a[i];
				case int[] a -> a[i];
				case short[] a -> a[i];
				case byte[] a -> a[i];
				default -> throw new IllegalArgumentException("Row indices must be integers");
			};
			if (index < 0 || index >= rowRange.size()) {
				throw new IllegalArgumentException("Row index out of range: " + index);
			}
			if (i > 0 && index <= indices[i - 1]) {
				throw new IllegalArgumentException("Row indices must be strictly increasing");
			}
			indices[i] = (int) index;
		}
		return indices;
	}

	private static NavigableSet<Integer> findEmptiedLines(List<GeoData> rows, BitSet removedRows) {
		TreeMap<Integer, Integer> keptRows = new TreeMap<>();
		for (int i = 0; i < rows.size(); i++) {
			Integer line = rows.get(i).getLine();
			if (line != null) {
				keptRows.merge(line, removedRows.get(i) ? 0 : 1, Integer::sum);
			}
		}
		keptRows.values().removeIf(count -> count > 0);
		return keptRows.navigableKeySet();
	}

	private static File getTargetFile(String path, SgyFile sgyFile) {
		Check.notEmpty(path);
		File target = new File(path);
		if (!target.isAbsolute()) {
			throw new IllegalArgumentException("Path must be absolute: " + path);
		}
		File folder = target.getParentFile();
		if (folder == null || !folder.isDirectory()) {
			throw new IllegalArgumentException("Folder does not exist: " + folder);
		}
		if (target.equals(sgyFile.getFile())) {
			throw new IllegalArgumentException("Rows cannot be saved over the open file");
		}
		return target;
	}

	private static void runInFxThread(Runnable action) throws InterruptedException {
		if (Platform.isFxApplicationThread()) {
			action.run();
			return;
		}
		CompletableFuture<Void> future = new CompletableFuture<>();
		Platform.runLater(() -> {
			try {
				action.run();
				future.complete(null);
			} catch (Throwable e) {
				future.completeExceptionally(e);
			}
		});
		try {
			future.get();
		} catch (ExecutionException e) {
			throw e.getCause() instanceof RuntimeException cause ? cause : new IllegalStateException(e.getCause());
		}
	}

	public record SeriesDescription(String header, @Nullable String unit, @Nullable String semantic) {
	}
}
