# Overview

UgCS GeoHammer is a desktop app for processing and visualizing geophysical survey data: GPR radargrams and sensor
time series (magnetometers, sonar, NMEA, any CSV). Java 21, JavaFX 21, plain Spring context (Spring Boot is only the
parent POM — no auto-configuration), Maven. Package root: `com.ugcs.geohammer`.

```bash
mvn clean package                    # build; Error Prone + NullAway (WARN) on main sources only
mvn test                             # all tests
mvn -Dtest=CsvParserTest#validCsv test        # single test class / method
mvn javafx:run                       # run the app
mvn checkstyle:checkstyle            # warnings only, never fails the build
```

# Domain Glossary

- **GPR file** — `TraceFile` (SEG-Y `GprFile`, GSSI `DztFile`). A profile of **traces**; each trace is a vertical array
  of **samples** (depth/time axis). Shown in `GPRChart`.
- **Data file** — sensor data as rows: `CsvFile`, `SonarFile` (svlog), `NmeaFile`. Shown in `SensorLineChart`.
- **Trace** — one position along a profile: a GPR `Trace` or one data row. Addressed by index; `TraceKey(file, index)`.
- **Column / series** — a named value per row (`Column` in `ColumnSchema`). A *series* is a column plotted in the
  chart; the terms are interchangeable. Columns have a unit, visibility (`display`) and `readOnly` (blocks user edits
  only; programmatic edits are allowed).
- **Semantic** — role of a column: Line, Mark, Latitude, Longitude, Altitude, Altitude AGL, TMI.
- **Line** — survey line: consecutive rows with the same value in the Line column. Line ranges are derived and cached
  per file. Lines are split, merged, cropped and removed via `TraceTransform`.
- **Mark / flag** — a marked trace. In memory a `FoundPlace` in the file's aux elements; persisted as the Mark column
  (CSV) or in meta (GPR).
- **Meta** — editable overlay over a source file that is never rewritten on save: line structure, marks, sample range,
  contrast, color scale. Stored as a JSON sidecar `<file name with ext>.geohammer` (`MetaDocument`). Used by GPR, sonar
  and NMEA files (`SgyFileWithMeta`); CSV files are rewritten instead. The geotagger writes only positions into the
  source of a file that is not open (`writePositionsToSource`), without applying meta.
- **Template** — YAML description of a CSV format (separators, header, column mapping, units, match regex). The
  template name also keys per-format user settings.
- **Grid** — spatial interpolation of a series onto a lat/lon raster. Params: cell size and blanking distance (gaps
  between data up to twice this wide are filled; elsewhere the grid ends one cell from the data, `GridMask`).
  A grid above an internal limit (50M cells) is rejected with an `IllegalArgumentException`. Render filters: range,
  analytic signal, hill shading, smoothing.
- **Palette** — value-to-color mapping (`PaletteType`: linear, gaussian, histogram) over a color ramp (`SpectrumType`).

# Data Model

- `SgyFile` is the root of every open file: `open`, `save`, `copy`, `createSnapshot`, `getGeoData`, aux elements,
  version, lock. `CsvFile` extends it directly; `SgyFileWithMeta` → `TraceFile` / `SonarFile` / `NmeaFile`.
- `GeoData` is one row: schema + `Object[]` values + timestamp. Meta-based files expose rows as `TraceGeoData` (a row
  pointing at a raw trace/packet index). GPR cropping edits meta rows only; raw traces stay intact.
- **Unsaved/version**: `setUnsaved(true)` assigns a new globally unique version; `isUnsaved()` compares it to the saved
  one. Any data mutation must call `setUnsaved(true)`.
- **Caches**: `tracesChanged()` invalidates derived per-file caches (line ranges, distances, sample statistics). Call it
  after changing rows/traces (`Model.reload` does it).
- **Undo**: `UndoModel` holds a bounded stack of `UndoFrame`s, each a list of per-file `FileSnapshot`s (row data or
  meta + optionally raw traces, spilled to temp files). Restoring a snapshot restores data, aux elements and version.
  Take the snapshot before mutating. A frame has an `origin` when all its files were locked with that origin
  (`SgyFile.withLock(files, origin, action)`); `UndoModel.undo(origin)` undoes the top frame only if it has that
  origin, which is how a caller undoes its own last modification. Series filters are intentionally not undoable (they
  add new columns).
- **Model** (`Model`) is the central state: open files and their charts, current file, map viewport (`MapField`),
  selected traces, flags. Most components get it injected.
- **Charts**: `Chart` builds every chart's root: a shared `ChartHeader` (close button, file name, eye toggle; a double
  click on the header toggles collapse) above the content node a subclass passes to `setContent`. The header exposes
  its state and controls (`collapsedProperty()`, `getCloseButton()`) and the chart subscribes; new header controls
  follow the same pattern instead of constructor callbacks. Close goes through `Chart.close()`.
- **Chart markers**: flags and selection pins sit `Chart.MARKER_OFFSET` below the plot top on both chart types (GPR:
  below `ProfileField.TOP_MARGIN`); the flag geometry is shared via `FoundPlace.FLAG_POLE_HEIGHT` and
  `ShapeHolder.FLAG`. GPR canvas margins live in `ProfileField` (`TOP_MARGIN`, `BOTTOM_MARGIN`).
- **Collapsed files**: a collapsed chart shows only its header, and its file is left out of the map and map line
  cropping. Session-only view state owned by the header; query it with `Model.isCollapsed`/`getExpandedFiles`.
  Processing, saving and MCP tools ignore it.
- **Reopening**: opening a file that is already open never creates a second instance. `Loader` reads a fresh instance,
  then on the FX thread `Model.initChart` closes the open one (`Model.closeFile`, so per-file state is dropped) and
  puts the fresh chart in its place. Discarding unsaved changes is confirmed by the user (explicitly chosen files only).
  `Api.openFile` differs: it shows no dialogs, waits until the file is open, so it is never called from the FX
  thread, and only selects a file that is already open.
- **Closing**: `Model.removeChart` then `Model.closeFile`. `FileClosedEvent` is only a notification published after the
  file left the model; listeners drop their own state and never close files themselves.
- **Locking** (`SgyFile.withLock`, in the API `Api.withLock`; a lock may carry an origin, the name of its caller) and
  optimistic version checks (`FileSummary.version`) are used only by the MCP layer; UI paths do not lock.

# Runtime

- **Startup**: `MainGeoHammer.init()` (launcher thread) creates `AnnotationConfigApplicationContext("com.ugcs")`; all
  beans including the main UI tree (`SceneContent`: map | profile | tool panel + status bar) are built here, off the
  FX thread. `start()` (FX thread) creates the scene, shows the stage, then starts the MCP server and opens files from
  arguments. Start anything that may touch AWT only after the stage is shown — AWT init during stage build deadlocks on
  macOS.
- **Shutdown**: closing the window calls `context.close()`; cleanup goes through `@PreDestroy`. Settings are written to
  disk only then (or on explicit `save()`).
- **Static access**: `AppContext` exposes the Spring context, primary stage and model for non-bean code.
- **Folders**: built-in `templates/`, `scripts/` and demo `data/` next to the app (working dir first, then the jar);
  user settings, templates and scripts in `~/.geohammer` (folders changed in Settings → Paths, kept on reinstall;
  a user file replaces the built-in one with the same name).
- **Python scripts**: a bundled CPython, unpacked from the jar into `~/.geohammer/python` on the first run, runs every
  script; no system Python is used. A script runs as a separate process, one undo frame per changed file, or with
  `"embedded": true` inside the JVM through Jep, reading and writing open files through `script_context.api()` (`Api`);
  then only the API operations add undo frames.
- **Threads**:
  - FX thread — scene graph changes, chart reload, undo stack changes, publishing UI events.
  - Shared virtual-thread `ExecutorService` bean — file loading, filters, gridding, scripts. Register long tasks in
    `TaskService` to show progress in the status bar.
  - `SinglePendingExecutor` — last-wins recomputation (grids, projections).
  - Map layers render to AWT `BufferedImage` on their own render queue thread; the map composes frames and repaints on
    the FX pulse via `PaintLimiter`.
  - Every script run has its own platform thread; scripts can run at the same time and run other scripts.
  - MCP requests run on virtual threads and hop to the FX thread only for UI work.

# Events

Spring events extending `BaseEvent`, published via `model.publishEvent(...)`. Delivery is synchronous on the
publishing thread; listeners that touch UI must tolerate non-FX publishers. Find listeners by searching usages.

- `FileOpenedEvent` — files finished loading (FX thread), files opened again included whether reloaded or kept.
  `FileOpenErrorEvent` — a file failed to open.
- `FileSelectedEvent` — active file changed (null when cleared). Tools and layers reload their state for it.
- `FileClosedEvent` — file closed; drop all per-file state (caches, undo frames, grids).
- `FileUpdatedEvent` — file columns or data changed (published by `Model.reload`).
- `FileCollapsedEvent` — file chart collapsed or expanded; map layers re-render.
- `FileRenameEvent` — file saved under a new name; re-key per-file state.
- `SeriesSelectedEvent` / `SeriesUpdatedEvent` — series selected / visibility or selection changed.
- `GridUpdatedEvent` — grid computed or cleared for a file.
- `FilterAppliedEvent` — a filter (`FilterType`) was applied to a file by the user; sent to usage analytics.
- `DepthRangeUpdatedEvent` — GPR depth window changed; synced to other GPR charts.
- `TemplateUnitChangedEvent` — x-axis unit changed; synced to charts with the same template.
- `TaskRegisteredEvent` / `TaskCompletedEvent` — background task lifecycle (`TaskService` only).
- `UndoStackChanged`, `ThemeSelectedEvent` — undo stack / theme changed.
- `WhatChanged(Change)` — generic invalidation. Key values: `justdraw` (repaint), `traceCut` (trace set changed),
  `traceValues` (sample values changed), `traceSelected`, `mapscroll`/`mapzoom`, `csvDataZoom`, `updateButtons`.

# API

`Api` is the public facade of the app operations. Operations on one open file are in its inner class `Api.FileApi`,
which `Api.getFile` and `Api.openFile` return, and operations on one series of a file are in `Api.SeriesApi`, which
`FileApi.getSeries` returns: `api.getFile("1.csv").getSeries("TMI").getStats()`. An open file is addressed by a string,
its file name or absolute path (`name` and `path` of `FileSummary`). A `FileApi` keeps the path and a `SeriesApi` the
path and the series name; every call finds the open file through `FileService.resolveFile`, which fails with the list of
open files when there is no such open file. Methods take explicit arguments and never expose model or service classes
(`SgyFile`, `GeoData`, `SurveySampling`): they take and return API-level classes of the `api.domain` package, records
such as `FileSummary`, `Line`, `SeriesSummary`, `SeriesStats`, `GridSummary`, `GridFilter`, `ScriptSchema` and enums
such as `FileType`, `FilterType`; `Assemblers` builds them from model classes. A script is addressed by its file name:
`Api.getScript` and `Api.listScripts` return `Api.ScriptApi`, which keeps the name; its `run` runs the script on open
files, waits until the run finishes and returns a `ScriptResult` with the output and the error of a failed run.
`Api.runScriptCode` runs Python code that is not a stored script inside the app; every changing API call of the code is
its own undo frame and the code gets no parameters. `ScriptSchema.embedded` tells whether a stored script is embedded;
`createScript` stores what the schema says, and the MCP tool `create_script` always stores an embedded script.
`Api.getApiReference` returns the reference of the API for script authors in Markdown. `ApiReferenceService` builds it
from the code: names, argument names, types and optional values (`@Nullable`) are read by reflection, the texts come
from three annotations. `@ApiDoc` is the description of an API
class, a public method of it, an `api.domain` type or a field: one string that starts with one sentence and goes on
after an empty line. `@ApiParam` (repeatable, names the argument) and `@ApiReturn` on a method describe an argument and
the result; one without them is shown only in the signature. The reference is a list of types: the API classes in the
order they are passed, then by name the types of the `api` packages that their methods and record components use. A type
has its text, the components of a record or the constants of an enum, and its public methods by name; every overload is
an entry of its own, by the number of arguments. The inner class `Markdown` of the service writes the document (nested
sections, lists, blocks) and joins the lines of a text that is wrapped in the source. The `@ApiDoc` of `Api` is the
first text of the reference and holds the rules for Python code, among them which Python exception a script catches for
a failed call (`ValueError`, `IndexError`, `OSError` or `RuntimeError`), how the code is run (Python version, packages,
globals, locks) and one example. The reference describes only embedded scripts: the command-line format of
stored scripts is legacy and is described neither there nor in the MCP tool descriptions. `JepInterpreterTest` pins
what the reference says about the conversion of Python values. No test checks the texts: that every public method,
`@Nullable` argument, domain type and field is described is a matter of review.
Arguments and results are strings, numbers and API-level classes, so that embedded Python scripts can call the API as
MCP tools do. Bulk numbers (series values, mark indices, GPR samples) are taken and returned as primitive arrays
(`double[]`, `int[]`, `double[][]`), with NaN for an empty value. A time is a `double`, seconds since 1970-01-01 UTC;
MCP tools show it as ISO 8601 text. In a script `Api.toNdArray` turns a returned array
into a numpy array; an array argument is a Python list or a numpy array of exactly the element type (float64 for
`double[]`, int32 for `int[]`), because Jep does not convert between dtypes.

Checks and conversions are written in the API methods; logic large enough to stand apart goes to a service of the
`api.service` package (`FileService`, `MarkService`, `SeriesService`, `CsvService`, `GprService`, `ImageService`,
`ScriptService`, `ApiReferenceService`), which works on model classes and is called only by `Api`. Logic shared with a
control goes into a service outside `api`. API methods are called from any thread: a method runs its UI work on the FX
thread through `Tasks` and waits for it, so callers never hop themselves; a method that waits for background work
(`openFile`) is never called from the FX thread.

Allowed calls: mcp → api, api → service, api → control (chart, map layer), control → service. Controls and services
never call `api` or `mcp`. Toolbar buttons do not go through the API yet: they call services directly and check
availability themselves. MCP tools call `Api` only, and `McpTools` locks files through it; the session id is the lock
origin, so `Api.undo(origin)` undoes only what the session did; `McpSession` keeps by file path the version its client
last read.

# Recipes

**Change file data and refresh**
1. Off the FX thread: snapshot (`file.createSnapshot()`, or `createSnapshotWithTraces()` when GPR samples change).
2. Mutate rows/traces/columns, then `file.setUnsaved(true)`.
3. On the FX thread: push the snapshot as an `UndoFrame`, then `model.reload(file)` (invalidates caches, reloads the
   chart, refreshes aux elements, publishes `traceCut`, `justdraw`, `FileUpdatedEvent`).

Line structure changes go through `TraceTransform`, which already does all of the above.

**Add a tool to the right panel**
1. Extend `ToolView` (or `FilterToolView` for apply-style filters running on the executor) as a `@Component`.
2. Implement `isVisibleFor(file)`, `updateView()`, `loadPreferences()`/`savePreferences()` (per-template keys in
   `Settings`), and an `@EventListener` on `FileSelectedEvent` calling `selectFile(...)` on the FX thread.
3. Register it in `OptionPane` (constructor parameter + toggle box; list order is display order).

**Support a file format**
1. Implement an `SgyFile` subclass (`SgyFileWithMeta` if the source should stay untouched and edits go to meta).
2. Add detection to `FileTypes` (extension and/or content probe) and a branch in `Loader.openFile`; order matters —
   text formats fall back to CSV.
3. Handle save paths in `Saver` and the chart type in `Model`; add the template name in `Templates`.

**CSV templates**
Matching (`FileTemplates.findTemplate`) reads the first lines of a file and tries `*.yaml` templates from the file's
own directory first, then the user templates folder, then the app `templates/` folder; the first `match-regex` hit
wins. No match opens the template editor when interactive, otherwise fails. User templates are never saved into the
app folder.

**Add an API operation**
Add the operation to `Api`, to `FileApi` or `SeriesApi` when it works on a file or a series; logic too large for the API
method goes to the matching service of `api.service`. If it needs logic shared with a control, put the logic into a
service outside `api` first. Describe every public method with `@ApiDoc`: one sentence, then after an empty line the
rest, ending with what the operation fails for. Of the overloads of a name the one with the most arguments holds the
full text; a shorter one says in its sentence what it does without the argument and refers to the full one (``See
`getValues(range)`.``) instead of repeating it. Add an `@ApiParam` for an argument and an
`@ApiReturn` for a result that its name and type do not describe (units, bounds). Describe a new `api.domain` type and
every field of it.
Mark an argument or a result that may be absent with `@Nullable` and say what its absence means; for an argument an
`@ApiParam` is required. A description states only what the code does and does not repeat what the signature shows.
It names a thing as the code does (the schema of a script, the semantic of a series, a locked file, an attribute of a
record) and explains such a name once in plainer words. A fact is stated once, where the operation or the type is
described: a description does not list what a returned type holds, says nothing of the implementation that a caller
cannot observe, and gives no advice that follows from the rest.

**Add an MCP tool**
Extend `McpTool` (`getName`, `buildSchema`, `invoke`; override `modifiesFiles()` for writes), register it in the
`McpTools` constructor. A tool gets app state and operations from `Api`, adding the missing methods there, and only
converts arguments and results to and from JSON; its `file` argument (a name or a full path) is passed to
`Api.getFile` as is. Results are JSON built by `McpAssemblers`: a tool that changes a file, a series or GPR samples
returns the summary of what it changed, as the matching get tool does, and puts other values next to it under
snake_case keys; a change that does not show in a summary (marks) returns only such values. Describe tools for
agents without source access; reference other tools as `{{tool_name}}`.
Locking, version checks and undo tracking are handled by `McpTools.callTool`.

# Packages

- `chart` — GPR and sensor charts; `chart/tool` — right-panel tools
- `format` — file types, readers and writers
- `map` — map view and layers (track, grid, satellite, radar, quality); layer drawing colors live in `MapColors`
- `model` — `Model`, events, undo, templates, column schema
- `service` — gridding, palettes, transforms, GPR processing, quality checks, survey geometry (`SurveyService`:
  line spacing from the track, `SurveySampling` in time), Python scripts, tasks
- `math` — interpolation, filters, statistics, projections
- `api` — thin app API over charts and services, for MCP tools and embedded scripts
- `mcp` — embedded MCP server (HTTP JSON-RPC on 127.0.0.1) and tools
- `template` — CSV template editor
- `settings`, `geotagger`, `feedback`, `release`, `analytics` — settings window and auxiliary features
- `view` — reusable UI controls, windows, themes; `util`, `io` — general helpers

# Reusable Utilities

- `Check` — preconditions; `Nulls`, `Strings` — null-safe helpers; `Result` — success/error value
- `Numbers` — fast number parsing; `Text` — text and multi-format date parsing; `Regex` — regex helpers
- `QuickSelect` — k-th element / median without sorting; `PrefixSum`, `SegmentTree`, `KdTree`
- `PrincipalComponents` — principal axes of points, or of the steps of a path counted by their length
- `FileTypes`, `FileNames`, `Templates` — file type detection, names, template name of a file
- `UserPaths` — user home and the `~/.geohammer` folder for user settings, templates and scripts
- `SphericalMercator`, `CoordinatesMath`, `UtmProjector` — coordinate math
- `SinglePendingExecutor`, `ReentranceGuard` — last-wins tasks, re-entrance guard
- `Views`, `Dialogs`, `Listeners`, `Bindings`, `UtilityWindow`, `PaintLimiter` — UI construction and wiring
