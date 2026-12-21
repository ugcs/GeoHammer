## Context

See proposal.md for the motivation. Before this change each tool in `mcp.tool` got `Model`, `UndoModel`, the loader,
the gridding and script services injected (`McpTools` took fifteen dependencies) and did everything itself: found the
open file, checked arguments, took snapshots, pushed undo frames, reloaded the chart and built JSON. The embedded
Python prototype (#1079) passes a Java object into the interpreter as `script_context.api`, so the methods of that
object are what a script calls. The structure of the layer is described in `spec/overview.md` (section "API" and the
recipes "Add an API operation", "Add an MCP tool"); this document records why it has that shape.

## Goals / Non-Goals

**Goals:**

- One place where an app operation is checked and run, used by MCP tools now and by embedded scripts later.
- An API that can be handed to Python as it is, without a wrapper per method.
- MCP tools that only convert JSON to arguments and results to JSON.
- The same behavior for agents as before, apart from the tool names and the result shape listed in the proposal.

**Non-Goals:**

- Routing toolbar buttons and tool panels through `Api`: they keep calling services and checking availability
  themselves. Moving them is a separate, wide refactor.
- Changing `TraceTransform`, the gridding service or the script coordinator beyond what the API needs to call them.
- A stable public API for third parties: the API is internal and changes with the app.

## Decisions

### 1. One facade with handles that keep an address, not an object

`Api` is a single Spring bean. Operations on one open file are in the inner class `Api.FileApi`, on one series in
`Api.SeriesApi`, on one script in `Api.ScriptApi`: `api.getFile("1.csv").getSeries("TMI").getStats()`. A handle keeps
only the address (the file path; the path and the series name; the script file name), and every call finds the open
file again through `FileService.resolveFile`.

- Why handles and not flat methods `api.getSeriesStats(path, series, range)`: a script reads better with objects, and
  the nesting gives the tool names their object for free (`FileApi.getSummary` → `get_file_summary`).
- Why an address and not the `SgyFile`: reopening a file replaces its instance (`Model.initChart`), and a script may
  keep a handle across that. A handle that held the instance would silently work on a closed file; a handle that
  holds the path either finds the current instance or fails with the list of open files.

### 2. Only API-level types cross the boundary

Methods take and return strings, numbers, booleans, lists and the records and enums of `api.domain` (`FileSummary`,
`SeriesSummary`, `SeriesStats`, `ValueRange`, `Line`, `GridParams`, `GridSummary`, `GridFilter`, `GprSummary`,
`FileSampling`, `ScriptSchema`, `ScriptResult`; `FileType`, `FilterType`, `Aggregation`). `Assemblers` converts model
classes to them and back. `SgyFile`, `GeoData`, `Column`, `GriddingResult`, `SurveySampling` and `ScriptMetadata`
never leave the API.

- Why: JEP exposes Java objects to Python directly, so every type in a signature becomes part of what a script can
  touch. Model classes are mutable and would let a script bypass snapshots, `setUnsaved` and the reload.
- Consequences for signatures, because the names and types are used from Python as they are: no accessor named like
  a Python keyword, no maps keyed by `Integer`, value ranges as a record instead of two loose ints.
- Alternative considered: a separate Python-facing wrapper over a Java-style API. Rejected: two surfaces to keep in
  step, for one consumer that does not exist yet.

### 3. Checks inline, large logic in `api.service`

Argument checks and conversions are written in the API method. Logic large enough to stand apart goes to a service
of `api.service` (`FileService`, `SeriesService`, `MarkService`, `CsvService`, `GprService`, `ImageService`,
`ScriptService`), which works on model classes and is called only by `Api`. Logic shared with a control belongs to a
service outside `api`. Allowed calls: `mcp` → `api`, `api` → service, `api` → control (chart, `GridLayer`),
control → service; controls and services never call `api` or `mcp`.

- Alternative considered: a service method behind every API method. Rejected as indirection without content for the
  many operations that are a check and one call.

### 4. Threads: the API is called from any thread and hops itself

MCP requests run on virtual threads; an embedded script will run on its own interpreter thread. An API method runs
its UI work on the FX thread through `Tasks.submitOnFxAndAwait` and waits for it, so callers never hop. Line edits
and GPR sample cropping run `TraceTransform` on the FX thread as the UI does. Series edits and the CSV import mutate
rows on the calling thread and hop only to push the undo frame and reload. `Api.openFile` waits for the loader and
for a queued FX task, so `FileService.openFile` starts with `Tasks.checkNotOnFx()`; it loads with the interactive
flag off, which is why no dialog and no template editor appear.

### 5. File data changes follow the recipe in one place

`Api.withUndo(file, task)` is the recipe "Change file data and refresh" of `spec/overview.md`:

1. `file.createSnapshot()` on the calling thread.
2. Run the task. If it throws, restore the snapshot on the FX thread, discard it and rethrow: a failed change leaves
   the file as it was.
3. `file.setUnsaved(true)`, then on the FX thread `undoModel.push(UndoFrame.of(snapshot))` and `model.reload(file)`,
   which invalidates the caches (`tracesChanged`), reloads the chart and publishes `traceCut`, `justdraw` and
   `FileUpdatedEvent`.

It is used by `createSeries`, `SeriesApi.setValues`, `SeriesApi.remove` and `importCsv`. The other changing
operations keep the path they already had:

- Lines, crops and GPR sample cropping go through `TraceTransform`, which snapshots, marks unsaved and reloads.
- `removeGprBackground` calls `TraceFile.removeBackground(undoModel)`, which pushes a frame with the raw traces, then
  publishes `FilterAppliedEvent` and, on the FX thread, `WhatChanged(traceValues)`.
- Marks (`MarkService`) call `setUnsaved(true)`, `model.updateAuxElements()` and publish `justdraw`; they push no
  undo frame.
- Series filters run in the chart and publish `FilterAppliedEvent`; they add a series and push no undo frame.
- Grids and their display options live in `GridLayer`, not in the file: no snapshot, no version change.

### 6. Undo ownership rides on the file lock

`SgyFile.withLock(files, origin, action)` takes an origin, the name of the caller. `UndoFrame` reads the lock origin
of its files when it is created and keeps it when all of them are locked with the same origin. `UndoModel.undo(origin)`
undoes the top frame only if it has that origin; `Api.listUndoFiles(origin)` returns the files of that frame so that
the caller can lock them first.

- Why the lock: undo frames are pushed on the FX thread, in `TraceTransform` and in `TraceFile`, far from the caller.
  The lock is on the file, so the origin reaches the frame without a parameter in every signature and without a
  thread-local, which would not survive the hop to the FX thread.
- A frame made by the user has no origin, since UI paths do not lock. So a caller's undo stops at the first step
  that is not its own, on any file, which is the rule agents already had.
- Alternative considered: the MCP layer remembering which frames its sessions pushed, as before (`McpSession` kept
  a deque of its frames and `McpTools` captured the frame pushed during a call). Rejected: an embedded script needs
  the same rule and has no MCP session.

### 7. MCP layer: convert, lock, check, track

A tool reads its arguments with `McpAssemblers`, calls `Api` and builds its JSON result with `McpAssemblers`.
`McpTools.callTool` wraps every call: `McpTool.getFilesToLock` → `Api.withLock(paths, session id, ...)` →
for a tool with `modifiesFiles()`, `McpSession.checkWrite` against `FileSummary.version` → `invoke` →
`McpSession.trackRead` for the locked files. `McpServer` listens to `FileClosedEvent` and `FileRenameEvent` to drop
or re-key the versions a session remembers. `build_grid` and `set_grid_filter` do not override `modifiesFiles()`:
they change no file data and no version.

Tool classes and names follow the API method: `FileApi.getSummary` is `GetFileSummary` / `get_file_summary`,
`SeriesApi.filter` is `FilterSeries` / `filter_series`. Results are the summary of what changed, with other values
next to it under snake_case keys.

- Why summaries instead of "operation completed": the agent needs the state after the change (counts, version,
  unsaved) for its next step, and one assembler per record keeps a summary identical wherever it is returned.

## Risks / Trade-offs

- [Agents with saved prompts or allow-lists that name old tools break] → No aliases: the server is used by agents
  that list the tools at the start of a session, and tool descriptions reference each other by the current names
  (`{{tool_name}}` is resolved, an unknown reference is logged). The rename table is in the proposal.
- [A held file does not hold back the user] → UI paths do not lock, so the user can edit a file during a long tool
  call. Unchanged by this change; the version check then rejects the agent's next write.
- [A call on a file busy with a long script fails after 30 seconds] → The error says to retry; `locked` in the file
  summary shows the state beforehand.
- [`Api.removeGprBackground` publishes `FilterAppliedEvent` on the calling thread] → Listeners already tolerate
  non-FX publishers (rule in `spec/overview.md`); the UI refresh is sent on the FX thread.
- [`Api.createScript` sends the "MCP script created" analytics event whoever the caller is] → Correct while MCP is
  the only caller; to be revisited when scripts get the API.
- [Handles resolve the file on every call] → A linear scan over the open files; negligible next to any operation.

## Migration Plan

Nothing to migrate in the app: no settings or file formats change. Agents get the new tool list when they connect.
User-facing documentation and prompt examples that name tools need the names from the rename table.

## Open Questions

- Two open files with the same file name: `FileService.resolveFile` returns the first one that matches a name, for
  writes too. The specs do not define this case. Options: reject an ambiguous name with the list of paths, or keep
  the first match.
- Undo after a filter: the descriptions of `undo` and `filter_series` say that undoing a step made before a filter
  leaves the filtered series in place. A CSV snapshot stores the rows with their column schema
  (`GeoDataCodec`), so restoring it looks like it drops a series added after the snapshot. The specs only state that
  a filter adds no undo step; the outcome for the filtered series needs a check in the app, and either the
  description or the behavior a fix.
- The name of the analytics event sent by `Api.createScript` once scripts can call it.
