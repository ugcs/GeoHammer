# GeoHammer script API

Python code that runs inside GeoHammer works with the files open in the app through the global `script_context`:

- `script_context.api()` is the API described here.
- `script_context.sources()` lists the files a stored script was started on; each has `path()`. For code that is not
  a stored script it lists the open files.
- `script_context.params()` holds the parameters of a stored script by name: `params.get("window")`. It is empty for
  code that is not a stored script.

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

## Rules

- Methods are called by their Java names: `api.getFile("survey.csv").getSeries("TMI").getStats().mean()`.
- A result with fields (a summary, statistics, a range, a line) is read by calling the field as a method:
  `summary.numValues()`, `line.range().start()`.
- A list result supports `len`, indexing, iteration and `in`. `None` is returned where a result is marked optional.
- A file is addressed by its file name or absolute path, a series by its name.
- A value index counts the values of a file from 0. In a GPR file a value is a trace.
- A `ValueRange` includes its start and excludes its end.
- A failed call raises a Python exception whose message is the reason of the failure.
- A change is shown in the app at once and can be undone there by the user. Every changing call is a separate undo
  step. Changes of marks are not added to the undo history.
- A stored script that changes files through this API sets `"stepwise_undo": true` in its description. Without it the
  run adds one more undo step on top of the steps of its calls.
- What the code prints is the output of the run.
- Python packages that the code imports are installed on the first run.

## Arrays

- Series values, mark indices and GPR samples are returned as Java arrays. They support `len` and indexing only:
  turn one into a numpy array with `api.toNdArray(array)` before computing on it. GPR samples become a 2D array.
- An array argument is a Python list of numbers or a numpy array of exactly the right dtype: `float64` for values,
  `int32` for indices. Other dtypes are rejected: cast with `array.astype(np.float64)` or `array.astype(np.int32)`.
  `np.flatnonzero` and `np.where` return `int64`.
- An empty value is NaN in both directions. A value that is not a number is read as NaN. Writing NaN clears the value.

## Types

Types that are passed as arguments are imported from Java:

```python
from com.ugcs.geohammer.api.domain import ValueRange, GeoPoint, GeoBounds, GridParams, GridFilter
from com.ugcs.geohammer.api.domain import Aggregation, FilterType
```

- `ValueRange(start, end)`. `file.getValueRange()` is the range of the whole file and
  `file.getValueRange(start, count)` a part of it, cut at the file bounds.
- `GeoPoint(latitude, longitude)` and `GeoBounds(min, max)` of two points, in degrees.
- `GridParams(cellSize, blankingDistance)`, in meters.
- `GridFilter(rangeMin, rangeMax, analyticSignal, hillShading, smoothing, palette, spectrum)`: the color scale range,
  three flags and the names of a palette and a spectrum.
- `Aggregation.MEAN`, `MIN`, `MAX`, `FIRST`.
- `FilterType.LOW_PASS`, `TIME_LAG`, `RUNNING_MEDIAN`.

A string is not accepted where one of these types is expected.

## api

| Call | Result |
|---|---|
| `listFiles()` | the open files |
| `getFile(path)` | an open file; fails with the list of open files when there is no such file |
| `getSelectedFile()` | the file selected in the app, optional |
| `selectFile(path)` | selects the file in the app and returns it |
| `isFileOpen(path)` | whether the file at the absolute path is open |
| `openFile(path)` | opens a file (CSV, SGY, DZT, SVLOG, NMEA) and returns it; a file that is already open is kept |
| `toNdArray(array)` | a numpy array of a returned Java array |
| `listSemantics()`, `listPalettes()`, `listSpectrums()` | the names of series semantics, grid palettes and spectrums |
| `getScreenshot()` | PNG image of the app window, a Java array of signed bytes |
| `listScripts()`, `getScript(name)` | the stored scripts and one of them |

## file

| Call | Result |
|---|---|
| `getPath()` | absolute path |
| `getType()` | `GPR`, `CSV`, `SONAR` or `NMEA`; compare as `str(file.getType()) == "CSV"` |
| `getSummary()` | `name()`, `path()`, `type()`, `templateName()`, `numValues()`, `numLines()`, `numSeries()`, `version()`, `unsaved()`, `locked()`, `selected()` |
| `getSampling()` | optional: `startTime()`, `endTime()` (Java instants, `str()` gives the ISO time), `durationSeconds()`, `sampleRate()`, `positionRate()`, `samplesPerPosition()`; rates are optional |
| `getParserWarnings()` | warnings of the CSV parser as text, empty when there are none |
| `getValueRange()`, `getValueRange(start, count)` | a `ValueRange` |
| `select()`, `isSelected()` | selects the file in the app; whether it is selected |
| `getChartImage()` | PNG image of the chart of the file |
| `listLines()`, `getLine(lineIndex)` | survey lines: `index()` and `range()` |
| `splitLine(valueIndex)` | the value becomes the start of a new line |
| `mergeLineWithNext(lineIndex)` | merges the line with the following one |
| `removeLine(lineIndex)` | removes the line with its values |
| `cropToRanges(ranges)` | keeps the values of the list of `ValueRange`, ascending and without overlaps; each range becomes a line |
| `cropToPolygon(points)` | keeps the values inside the polygon, a list of `GeoPoint` |
| `getMarks()` | value indices of the marks, ascending |
| `addMark(valueIndex)`, `removeMark(valueIndex)` | whether a mark was placed or removed |
| `addMarks(valueIndices)`, `removeMarks(valueIndices)` | the number of marks placed or removed; indices that do not apply are skipped |
| `removeAllMarks()` | the number of marks removed |
| `listSeries()`, `getSeries(name)` | the series of the file and one of them |
| `getSelectedSeries()` | the series selected in the chart, optional |
| `createSeries(name, unit, values)` | creates a series and returns it; `unit` and `values` may be `None`, values are written from index 0 |
| `exportCsv(seriesNames)` | writes the data to a temporary CSV file and returns its path; `None` exports every series |
| `importCsv(path, seriesNames)` | loads the columns of a CSV with one row per value of the file; `None` imports every column |
| `estimateLineSpacing()` | distance between survey lines in meters, optional |
| `estimateGridParams(lineSpacing)` | `GridParams` for the line spacing, optional |
| `getGridSummary()` | optional: `seriesName()`, `params()`, `width()`, `height()` |
| `getGridImage(width)`, `getGridImage(width, bounds)` | PNG image of the grid or of its part in a `GeoBounds` |

GPR files only:

| Call | Result |
|---|---|
| `getGprSummary()` | `numTraces()`, `numSamples()`, `sampleIntervalNanos()`, `airSampleLength()`, `soilSampleLength()`, `airSampleDensity()`, `backgroundRemoved()` |
| `getDecimatedGprSamples(traceBucketSize, sampleBucketSize, traceRange, sampleRange)` | mean samples of the buckets: a row per bucket of traces, a value per bucket of samples, NaN for a bucket without samples |
| `removeGprBackground()` | subtracts the average trace from every trace |
| `cropGprSamples(start, count)` | keeps the samples from `start` to `start + count` of every trace |

## series

| Call | Result |
|---|---|
| `getName()` | series name |
| `getSummary()` | `name()`, `semantic()`, `unit()`, `description()`, `visible()`, `readOnly()`, `selected()` |
| `getStats()`, `getStats(range)` | `range()`, `numNulls()`, `hasValues()`, `min()`, `max()`, `mean()`, `stddev()`, `median()`, `percentile1()`, `percentile5()`, `percentile25()`, `percentile75()`, `percentile95()`, `percentile99()` |
| `getValues()`, `getValues(range)` | the values |
| `getDecimatedValues(bucketSize, aggregation)`, `getDecimatedValues(bucketSize, aggregation, range)` | one aggregate per bucket of consecutive values, NaN for a bucket without numbers |
| `setValues(values)`, `setValues(values, start)` | writes the values from index 0 or `start`; fails for a read-only series and past the end of the file |
| `select()`, `isSelected()` | selects the series in the chart; whether it is selected |
| `remove()` | removes the series; fails for a read-only series |
| `filter(filterType, filterParameter)` | writes the filtered values to a new series (`_LPF`, `_LAG`, `_RM` suffix) and returns it; the parameter is the filter length, the shift or the window, in values |
| `buildGrid(gridParams)` | builds the grid of the series, shows it on the map and returns its summary |
| `getGridFilter()`, `getDefaultGridFilter()` | display options of the grid of the series and their defaults |
| `setGridFilter(gridFilter)` | changes the display options of the grid |

## script

| Call | Result |
|---|---|
| `getSchema()` | `fileName()`, `displayName()`, `description()`, `templates()`, `operatingSystems()`, `parameters()` |
| `getCode()` | Python source of the script |
