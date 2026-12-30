## Context

`Api.getApiReference` returns the resource `src/main/resources/api-reference.md` (147 lines). The MCP tool
`get_api_reference` passes it to agents that write code for `run_script_code`. See proposal.md for the motivation.

What the code already gives:

- The main sources are compiled with `-parameters` (`pom.xml`), so argument names are available at run time.
- JSpecify `@Nullable` is kept at run time and is read from the annotated type of a result, an argument or a record
  component.
- Record components and enum constants are returned by reflection in declaration order. Methods are not:
  `Class.getDeclaredMethods` and `Class.getClasses` have no specified order.
- Several domain records already carry the facts as comments (`// meters`, `// exclusive`).
- `Api` has 4 public classes with about 90 public methods; `api.domain` has 18 types, all records or enums.

## Goals / Non-Goals

**Goals:**

- Names, argument names, types and optionality in the reference come from the code.
- Every public method of the API classes and every domain type is described, and a test fails when one is not.
- Every operation and every type is described in one structure, close to a numpy docstring: a sentence, a longer
  description, parameters and the result.
- The annotations do not get in the way of reading the code: each is one flat line or one text block above the
  method, and the signature stays as it is.
- The text is compact and reads as one document.

**Non-Goals:**

- A general documentation tool: the builder knows only what the API classes use (records, enums, lists, arrays).
- Examples per operation and links between entries: the opening has one example, an entry names another operation
  in backticks.
- Caching the built text.

## Decisions

### 1. Three flat annotations hold the text, reflection gives the rest

All in `com.ugcs.geohammer.api`, with runtime retention:

| Annotation | Holds | Put on |
|---|---|---|
| `@ApiDoc("...")` | the description, one string | API classes, their public methods, types, record components, enum constants |
| `@ApiParam(name = "...", value = "...")` | the description of one argument; repeatable | methods of API classes |
| `@ApiReturn("...")` | the description of the result | methods of API classes |

The texts are Markdown. A text that fits its line is a plain string, a longer one a Java text block. The first
paragraph of the `@ApiDoc` of an operation and of a type is one sentence; the rest follows after an empty line:

```java
@ApiDoc("""
        Creates a series in the file and returns it.

        The series is shown in the chart. Fails when the name is empty, when the series exists, and for
        more values than the file has.""")
@ApiParam(name = "unit", value = "Unit of the values; `None` for no unit.")
@ApiParam(name = "values", value = "Values to write from index 0; `None` for a series without values.")
public SeriesApi createSeries(String seriesName, @Nullable String unit, double @Nullable [] values)
```

The first version of this decision had one `@ApiDoc` with `details`, `returns`, `raises` and `section` attributes and
an `@ApiDoc` on every method parameter. It was dropped after it was written: annotations inside the signatures and
nested `@Raises` with class literals made the methods hard to read. What the split gives up:

- An argument is named by a string, which can differ from the code. The coverage test fails for an `@ApiParam` that
  names no argument of its method or names one twice.
- The sentence and the longer text are one string, so their split is a convention. The coverage test checks that the
  first line is a sentence followed by an empty line.
- Failures have no part of their own: a "Fails when ..." sentence in the description states them. Most of them were
  one kind of failure with a list of conditions, which reads as a sentence. The opening says once which Python
  exception a script catches for which kind of failure.

Alternatives: keeping the Markdown resource (drifts, cannot be checked against the code); Javadoc with a doclet or an
annotation processor (the project writes no Javadoc, and a processor in the same Maven module needs a second
compilation pass).

### 2. What carries the annotations

| Element | Annotation |
|---|---|
| `Api`, `FileApi`, `SeriesApi`, `ScriptApi` | `@ApiDoc` required |
| public method of these classes | `@ApiDoc` required on every method. Of the overloads of a name the one with the most arguments holds the full text; a shorter one has one sentence on what it does without the argument and a reference to the full one |
| argument | `@ApiParam` where the name and the type do not say everything; required for a `@Nullable` argument, which says what its absence means |
| result | `@ApiReturn` where the type and the sentence do not say everything |
| type of `api.domain` | `@ApiDoc` required |
| record component, enum constant | `@ApiDoc` required |
| other public method of a domain type (`ValueRange.size`, `SeriesStats.hasValues`, `SeriesStats.ofNulls`, `FileSampling.durationSeconds`) | `@ApiDoc` required |

At first only the overload with the most arguments was described and a shorter one was listed with its signature
only. Since the methods of a class are a plain list (decision 3), every overload is an entry of its own, and an entry
with nothing but a signature reads as a gap. So every overload has a text: the full one stays with the overload that
has the most arguments, and a shorter one says what it does without the argument and refers to the full one
(``See `getValues(range)` for the returned values``), so that the two texts cannot disagree.

### 3. No sections: the methods of a class are a plain list

The methods of a class are one list in the order of their names. An earlier version grouped them into sections
(General, Files, Lines, Marks, Series, Grid, CSV, GPR, Scripts, Locks and undo) with an `@ApiSection(Section.X)` on
every method and an enum that gave the order of the sections. It was dropped by the user: a plain list is simpler to
generate and to read, a name is found without knowing its section, and every method carries one annotation less.
What it gives up: related calls that start with different verbs, such as `addMark` and `removeMark`, are apart.

### 4. Order of the document

1. API classes in the order `Api`, `FileApi`, `SeriesApi`, `ScriptApi`.
2. In a class: methods by name; overloads of a name by number of arguments.
3. After the API classes the types they use, by simple name.

Reflection gives no order of methods, so one has to be chosen, and the order of names needs nothing in the code.
Alternatives: an order number in the annotation (has to be renumbered on every insert); declaration order read from
the class file through Spring's ASM metadata (works, but hides an ordering rule in an unusual place).

### 5. Signatures

Rendered from `Method`, `Parameter` and `RecordComponent`:

- `name(arg: Type, arg: Type) -> Type`; no arrow for `void`.
- Types by simple Java name: `String`, `int`, `double[]`, `List<GeoPoint>`, `FileApi`. A boxed type is shown as its
  primitive. A type variable is shown by its name (`withLock(...) -> V`).
- A static method has the name of its type in front: `SeriesStats.ofNulls(range: ValueRange) -> SeriesStats`.
- `@Nullable` on the type adds ` | None`: `getSelectedFile() -> FileApi | None`, `unit: String | None`.

Java names are kept because the rules of the reference depend on them: a `double[]` result is a Java array that
`toNdArray` converts.

To make optionality true, `@Nullable` is added to the arguments that the code accepts `null` for: `values` of
`FileApi.createSeries`, `seriesNames` of `exportCsv` and `importCsv`, `lineSpacing` of `estimateGridParams`,
`parameters` and `paths` of `ScriptApi.run`. For the same reason the `error` component of `ScriptResult`, which is
`null` for a run that succeeded, gets `@Nullable`. NullAway checks `@NullMarked` code only, so this adds no warnings.

### 6. Layout

````
# Api

<text of Api: script_context, example, rules, arrays>

## Methods

### toNdArray

`toNdArray(data: Object) -> NDArray<Object>`

### toNdArray

`toNdArray(data: Object, numRows: int, numColumns: int) -> NDArray<Object>`

Turns a Java array into a numpy array.

Without `numRows` and `numColumns` a flat array becomes a 1D array ... Fails when the rows of a `double[][]` have
different lengths.

*Parameters*

- `data: Object`

  Java array of numbers that the API returned, flat or `double[][]`.

*Returns*

- `NDArray<Object>`

  The array as `numpy.ndarray`.

# FileApi

<text of FileApi>

## Methods
...
# Aggregation

How the values of a bucket become one value.

## Enum Members

- `MEAN`

  Mean of the numbers.

# ValueRange

`ValueRange(start: int, end: int)`

A range of value indices.

A call that takes a range fails when the range is not inside the data.

## Attributes

- `start: int`

  Index of the first value, 0 or more.

- `end: int`

  Index after the last value, not below `start`.

## Methods

### size

`size() -> int`

Number of values.
````

- Every type is a section of the first level: the API classes, then the types they use. There is no heading above
  the types.
- A method is an entry under a heading with its name: its signature, the text of its `@ApiDoc`, then `Parameters`
  and `Returns`. Every overload is an entry of its own under the same name; the one with the most arguments has the
  full description, a shorter one a sentence and a reference to it.
- `Parameters` lists only the arguments that have an `@ApiParam`, in the order of the signature, and `Returns` is
  there only with an `@ApiReturn`: the signature already shows every name and type, and a list that repeats them
  adds lines without facts. An entry of a method such as `getPath` is its signature and one sentence.
- An item of these lists is the name and the type in a code span and the description as a paragraph of the item.
- A record shows its constructor signature, its text, its components under `Attributes` (a component is passed to
  the constructor and read as a method of the same name; every component is described) and its other methods under
  `Methods`, as the methods of an API class. An enum lists its constants under `Enum Members`.
- The inner class `Markdown` of the service writes the document. It keeps the level of the open sections and of the
  open lists, so a caller starts and ends a section or a list and adds blocks, and does not count heading marks or
  indents; blocks are separated by one empty line.
- `Markdown` joins the lines of a paragraph and of a list item: a text is wrapped to fit its Java source, and the
  wrapping would otherwise show in the reference at random places. Headings, the start of a list item and code
  blocks are left as they are.

### 6a. Failures are stated in the description

A script catches a Python exception, not the Java one: Jep raises `ValueError` for `IllegalArgumentException`,
`IndexError` for `IndexOutOfBoundsException`, `OSError` for `IOException` and `RuntimeError` for anything else,
subclasses included, and rejects a Java exception class in an `except` clause.
`JepInterpreterTest.javaExceptionIsRaisedAsMatchingPythonException` pins this. The opening of the reference states
the rule once; the description of an operation says what it fails for and does not repeat the kind of the exception.

A failure of every operation of a class is stated once in the text of the class: a file that is no longer open, a
series the file no longer has, a script that is no longer stored.

### 6b. Markdown stays the format

The reader is a language model, and a person who reviews the built reference. Markdown is kept for both:

- JSON would spend tokens on quotes, braces and escaped line breaks and would make every text one escaped string; it
  pays off for a program that picks fields, and nothing picks fields here.
- Plain text in the numpy layout (underlined section names) carries the same structure and no code spans, so a name
  like `count` would not stand apart from the word.
- Markdown gives headings for the hierarchy of a type, its parts and its methods, code spans for everything that is
  typed as it is, and one fenced example. No tables and no nesting below one list level are used in entries.

### 7. Text of `Api` holds the general rules

The `@ApiDoc` of `Api` is the first text of the document, under the heading of `Api`: the current "GeoHammer script
API", "Rules", "Arrays" and the import line of "Types", revised; the import rule names records and enums and their
one package, as the reference has no "Types" heading. "Rules", "Runs" and "Arrays" are bold labels and not
headings: the text sits inside the section of `Api`, and a heading of its own would break the levels. "Runs" holds
what is true of every run of Python code, whoever starts it: the Python version, when packages are installed, new
globals for every run, and `withLock` for exclusive access. The text has one example, the opening one. It also
states once what would otherwise repeat in many descriptions:

- every changing call adds one undo frame, and the exceptions: marks, `filter`, `buildGrid`, `setGridFilter`;
- which operations are rejected on which file type, as the `app-api` spec states it: GPR operations on a file that is
  not GPR; CSV export and import, filtering, selecting and removing a series on a GPR file;
- a change is shown in the app at once and marks the file as unsaved.

`script_context` (`api()`, `params()`) is described here; `ScriptContext` gets no annotation.

Names that the API takes and returns as strings (roles, palettes, spectrums, parameter types) are listed in the text
of the `list*` call or of the field that holds them, since a reader cannot call `listSemantics()` while reading. The
coverage test fails when a name of the code is not in the reference.

What the texts say about Python values is pinned by cases of `JepInterpreterTest`: a list, a dict and a function as
arguments, a returned list and map, a `byte[]` that `bytes()` rejects and numpy turns into bytes, a numpy array that
is a copy, globals that are not kept for the next run.

The rule on failed calls names the four Python exceptions of decision 6a.

### 8. `ApiReferenceService` builds the text

`com.ugcs.geohammer.api.service.ApiReferenceService`, a `@Service` without dependencies and without state:
`String buildReference(List<Class<?>> types)`. The classes are written in the order they are passed, so the text of
the first one opens the document. `Api.getApiReference` calls it with its four classes and no longer throws
`IOException`.

The other types are found by walking the signatures of the public methods and the record components of the passed
classes, through lists and arrays, and on through the types found: a reached class of the `com.ugcs.geohammer.api`
packages that was not passed is written after the passed ones. Classes such as `NDArray` and `Callable` are of other
packages and are shown by name only.

Taking the classes as an argument keeps the service free of a reference back to `Api`.

The reference is built on every call, on the calling thread: no FX thread, no events, no file data. It is read about
once per agent session, so there is nothing to cache.

### 9. The texts are not tested

The generator and the texts had two test classes: `ApiReferenceServiceTest` pinned the layout of the document on
fixture classes, and a coverage test over the real classes failed for a public method, a `@Nullable` argument, a
domain type or a field without a description and wrote the built reference to `target/api-reference.md`. Both were
deleted after the code review: the layout tests broke with every change of the layout, and the coverage test
repeated the type discovery of the generator. Whether everything public is described is a matter of review.
`JepInterpreterTest` still pins what the reference says about the conversion of Python values.

### 10. Content taken from the MCP tool descriptions

| Knowledge | Goes to |
|---|---|
| Marks are saved with the file; the Mark series shows them as 1/0 | `FileApi.getMarks` / `addMarks` |
| Grid replaces the grid of the file; size limit; rejected without values or for an extent below the cell size | `SeriesApi.buildGrid` |
| Cell size and blanking distance in meters; what the blanking distance fills | `GridParams` components |
| Line spacing comes from the track geometry, not the line structure; how grid parameters derive from it | `estimateLineSpacing`, `estimateGridParams` |
| Import: header, one row per value in file order, matched by header, read-only overwritten, new header creates a series, Mark column recreates marks, failure changes nothing | `FileApi.importCsv` |
| Export: all values with the changes of the session, temporary file is not removed | `FileApi.exportCsv` |
| Filter: meaning of the parameter for each filter, `result[i] = source[i + N]`, filtering a result again, reversed by `remove` | `SeriesApi.filter` (the parameter in its `@ApiParam`) |
| Filter: what each filter does and its result suffix | `FilterType` constants |
| Script run: one run per file, the undo frames of the script, the file on disk is not changed, may take minutes | `ScriptApi.run` |
| Sampling: rates in Hz, what a position update is, reads every value | `FileSampling` and its components |
| Open: no dialogs, CSV without a template fails, already open file is kept | `Api.openFile` |
| Grid image needs a built grid and may fail until the grid is drawn | `FileApi.getGridImage` |
| `numValues` is traces for GPR, `version`, `locked`, `templateName` | `FileSummary` components |
| `readOnly` (parsed from the source), `semantic`, `description`, `visible` | `SeriesSummary` components |
| GPR summary units; layout of decimated samples; background removal is a no-op when done | `GprSummary`, GPR methods |
| Script schema and parameter fields, parameter types | `ScriptSchema`, `ScriptParameter`, `listScriptParameterTypes` |
| Lock origin, undo of the caller's own last change | `Api.withLock`, `withUndo`, `listUndoFiles`, `undo` |

A second pass compared every tool description, every argument description and the instructions of the MCP server
with the built reference and added what was missing, each fact checked against the code first:

| Knowledge | Goes to |
|---|---|
| What a data file and a GPR file hold, indices in file order, what a mark is | `FileType` |
| The file on disk has no unsaved changes, read the data through the API | rules of `Api` |
| What an embedded script gets: `params` and `source-path` | opening of `Api` |
| Python type of a parameter value, a parameter without a value, a series by its `semantic` | `ScriptParameter` components |
| Defaults of a created script (display name, templates); where it shows up | `Api.createScript` |
| Template names a script applies to (`csv`, a CSV template, `sgy`, `dzt`, `SVLOG`, `nmea`) | `ScriptSchema.templates` |
| Hidden parameters get the default value; `semantic` rules; path parameters are not for outputs | `ScriptParameter` components |
| Output is the last 20000 characters | `ScriptResult.output` |
| A file that opens too long goes on opening; the user makes a missing CSV template in the app | `Api.openFile` |
| A run is a task the user can cancel | `Api.runScriptCode`, `ScriptApi.run` |
| The app keeps a limited number of undo frames | `Api.undo` |
| Row N goes to value N; a number other than 0 in the Mark series is a mark | `FileApi.importCsv` |
| Order of exported columns; the Mark series as 1/0; created series are exported | `FileApi.exportCsv` |
| Which traces and samples a row and a value cover; which values a bucket covers | results of `getDecimatedGprSamples`, `getDecimatedValues` |
| Direction of a positive and a negative time lag | `filterParameter` of `SeriesApi.filter` |
| First and last color outside the bounds; magnitude of the analytic signal; Gaussian smoothing; the three palettes | `GridFilter` components |
| Positions come at a lower rate than values | `FileSampling` |
| What decides that a series is read-only | `SeriesSummary.readOnly` |
| Statistics of one line | `Line.range` |

The command-line format of stored scripts is legacy and the embedded format is the target, so its contract (the
command line, the temporary copy and its format, flags of `BOOLEAN` parameters, writing the result back,
`script_utils`, the exit code) is in no text: neither in the reference nor in the descriptions of `create_script`,
`run_script` and `list_scripts`. The app still lists and runs such scripts, so `ScriptSchema.embedded` tells the two
kinds apart, and the reference says of a script that is not embedded only that it is of the legacy format and adds
one undo frame for a changed file. `createScript` stores what the schema says, so that a schema that is read can be
stored again unchanged; `create_script` always stores an embedded script and its description holds the contract of
one.

`FileSummary.numSeries` counts the series of every file. It was 0 for a GPR file while `listSeries` returned the
series of its traces, and the reference states no number for a file type: a GPR file may have series.

Storing a script removes the requirements file written for the code the script had (`ScriptDependencies`
`removeRequirements`): the file is written once, from the imports of the code, so a script stored again with other
imports would get the packages of its old code.

`withUndo` stays as it is: its snapshot is the state before the task, and its undo frame is pushed after the task is
done, above the frames of the calls of the task. Pushing the frame before the task, suppressing the frames of the
calls and replacing them by one frame at the end were considered and not taken.

The texts were cut to what a caller cannot derive, after the reference stopped fitting into a tool result (49 KB;
38 KB after the cut). The rules of the cut:

- a fact is stated once: where the operation or the type is described, not also in the opening rules (what a mark
  is, which calls a GPR file rejects); the one exception is a short rule that lines, ranges and mark indices are
  stale after a call that removes values or renumbers lines, which no single operation states;
- an argument or a result has a text only when it says more than the name and the type, and a description does not
  list what a returned type holds (`getSummary`, `getSchema`);
- no internals: that a `FileApi` keeps a path, that sampling reads every value, how `estimateGridParams` derives its
  values, how long to wait for a grid;
- no purpose hints and no advice that follows from the rest (what a crop is good for, the examples of the opening,
  the example of `createScript`);
- an overload refers to the full one with ``See `name(args)`.`` alone.

Left out on purpose, though true: a cancelled run is not stopped; a package is found by its import name; a run has
no origin; the output of a run keeps its last 20000 characters (this stays in `ScriptResult.output`). `toNdArray`
keeps the note that the code needs `import numpy`, as the call fails without it in an app that has no numpy yet.
The texts, the MCP tool descriptions and this change say "undo frame", as the app does; requirements of the main
specs that this change does not touch still say "undo step".

The delta of `script-execution` and the two changed `app-api` requirements on script runs describe the runtime as it
is in the code; no code was changed for them. Against the main specs the runtime had dropped: the copy of a GPR or
sonar file for an embedded script, one undo frame for a whole embedded run, the wait of an embedded run for another
one, the rejection of a run on a file another script works on and of an embedded script that runs a script, and the
check of a line parameter before the script starts. The `uxo-anomaly-marker` spec follows the script, which is not
changed: a run adds a frame for each of its two series, and the marks, set last and without a frame, come back with
the first Undo. What `toNdArray` does when numpy is not installed was not tried, so the delta says nothing of it.
`createScript` says to set `embedded`: a script stored without it is of the legacy format.

`isFileOpen` stays as it was: it takes an absolute path, and a file name alone is not matched.

`createSeries` and `buildGrid` do not reject a GPR file, though they make no sense on it: the rules of `Api` and the
description of `build_grid` say so, and no check is added.

`splitLine` checks the Line series before it runs, as `cropToRanges` does: without one the split failed halfway,
after its undo snapshot was saved.

`GridSummary` got `bounds`, the corners of the grid from `GriddingResult`: drawing a part of the grid takes bounds,
and without the field a caller had to derive them from the position series.

Not taken: when an agent should call a tool and when not (scripts only on request, reading descriptions first,
choosing export over paging), page sizes and bucket caps of MCP reads, the optimistic version check and the undo
scope of MCP sessions, which controls the app shows for a script parameter, and that `setGridFilter` fails without a
grid: the API method does not check it.

### 11. Writing rules for the descriptions

- `@ApiDoc` of an operation and of a type starts with one sentence: a third person verb for an operation ("Removes a
  survey line with its values."), a noun phrase for a type ("A range of value indices."). A sentence that already
  says what is returned needs no `@ApiReturn` ("Gets the absolute path of the file.").
- After an empty line, what the sentence leaves out, in this order: how it works, what it does to data that exists,
  limits, undo when it differs from the general rule, and last "Fails when ..." with the conditions that a caller
  should know of.
- `@ApiParam`, `@ApiReturn` and the `@ApiDoc` of a field: a noun phrase that starts with a capital letter and ends
  with a period, with the unit and the bounds, what leaving an argument out does and what `None` means. Not written
  for an argument or a result that its name and type describe (`path`, `seriesName`, a returned `FileApi`).
- Nothing the signature shows: no types, no "optional", no repeated argument list.
- A description states only what the code does: the facts were checked against `TraceTransform`, the services of
  `api.service`, the filters and `SurveySampling`. This corrected two texts taken from the MCP descriptions: a
  running median subtracts the median of the window from the value, and cropping to a polygon splits a line that
  leaves the polygon and comes back.
- One term per concept, as in the glossary of `spec/overview.md`: value, value index, series, line, mark.
- A thing is named as the code names it, since the reader types and searches that name: the schema of a script
  (`getSchema`, never its "description", which is a field of the schema), the semantic of a series, a locked file
  (`withLock`, `locked`), an attribute of a record and a member of an enum (the headings of the reference), an
  image. A plainer word explains such a name once ("semantic, its role in the file"). The one exception is
  `GridFilter`, which the texts call the display options of a grid: "filter" already names the filters of a series.
- Comments on domain records that state the same fact are replaced by the annotation, not kept next to it.

## Risks / Trade-offs

- [The text is spread over about 300 annotations, so nobody sees the whole document in a diff] → writing rules of
  decision 11; a task compares the built document with the old reference and the MCP descriptions before the
  resource is removed.
- [The reference grows: 1,645 lines and 43 KB, about 10 thousand tokens, against the 147 lines of the hand-written
  one] → accepted for one structure and full coverage; general facts are stated once in the text of `Api` and of
  the other classes, and arguments and results that need no description are not listed.
- [Whether an argument or a result gets a description is a judgment, so the reference can slide back to thin
  entries] → left to review of the built reference.
- [Sorting by name separates related calls, such as `addMark` and `removeMark`] → accepted for a list that needs no
  grouping in the code (decision 3); a description names the related call where it matters.
- [Annotations make `Api.java` longer] → accepted; text blocks keep long texts readable.
- [A text block with mixed tabs and spaces keeps unwanted indentation; `Api.java` is indented with tabs, most domain
  records with spaces] → each text block follows the indentation of its file; the builder trims the text.
- [`@Nullable` on an argument that the code does not accept `null` for would promise too much] → added only where the
  method handles `null` today, listed in decision 5.

## Resolved Questions

- Jep 4.4 passes a Python function where `withLock` and `withUndo` take a `Callable`
  (`JepInterpreterTest.pythonFunctionIsPassedAsCallable`), so their descriptions say that the task is a function
  without arguments.
- Jep raises a Python exception of a fixed kind for a Java one (decision 6a); the opening of the reference states
  the rule.
