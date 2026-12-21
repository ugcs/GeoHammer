## 1. Caller-owned undo

- [x] 1.1 Add the origin to `SgyFile.withLock(files, origin, action)` and `getLockOrigin()`, with a nested lock
      keeping the outer origin; verify with `mvn -Dtest=SgyFileTest test`
- [x] 1.2 Give `UndoFrame` the lock origin shared by its files and add `UndoModel.undo(origin)`, `peek()` and
      `getFiles(frame)`; verify with `mvn -Dtest=UndoFrameTest test`

## 2. API layer

- [x] 2.1 Add the `api.domain` records and enums (`FileSummary`, `SeriesSummary`, `SeriesStats`, `ValueRange`, `Line`,
      `GridParams`, `GridSummary`, `GridFilter`, `GprSummary`, `FileSampling`, `GeoPoint`, `GeoBounds`,
      `ScriptSchema`, `ScriptParameter`, `ScriptResult`, `FileType`, `FilterType`, `Aggregation`); verify with
      `mvn -Dtest='FileSamplingTest,GridParamsTest,SeriesStatsTest,ValueRangeTest' test`
- [x] 2.2 Add `Assemblers` converting model classes to the API classes and back; verify with
      `mvn -Dtest=AssemblersTest test`
- [x] 2.3 Add the `api.service` services (`FileService`, `SeriesService`, `MarkService`, `CsvService`, `GprService`,
      `ImageService`, `ScriptService`) with the logic taken out of the MCP tools; verify with
      `mvn -Dtest=GprServiceTest test`
- [x] 2.4 Add `SurveySampling` and `SurveyService.getSampling` for the file sampling; verify with
      `mvn -Dtest=SurveyServiceTest test`
- [x] 2.5 Add `Api` with `FileApi`, `SeriesApi` and `ScriptApi`, `withLock`, `withUndo`, `listUndoFiles` and
      `undo(origin)`; verify that no method signature has a class outside `api.domain` and the JDK
- [x] 2.6 Add the FX helpers to `Tasks` (`submitOnFxAndAwait`, `awaitCompletion`, `checkNotOnFx`) that API methods
      use to run UI work and wait for it; verify that `FileService.openFile` rejects a call from the FX thread

## 3. MCP layer over the API

- [x] 3.1 Add `McpAssemblers` for reading arguments and building JSON results with snake_case keys; verify with
      `mvn -Dtest=McpAssemblersTest test`
- [x] 3.2 Rewrite `McpTools.callTool` over `Api`: lock through `Api.withLock` with the session id as the origin,
      version check and read tracking by file path; verify that `McpTools` depends on `Api` only
- [x] 3.3 Remove the undo frames from `McpSession` and keep the read versions by file path, following a closed and a
      renamed file; verify with `mvn -Dtest=McpSessionTest test`
- [x] 3.4 Rename and rewrite the tools of `mcp.tool` after the API operations (rename table in proposal.md), each one
      converting arguments, calling `Api` and returning the summary of what it changed; remove `ScriptTool`; verify
      that no tool imports a class of `model`, `format`, `service`, `chart` or `map`
- [x] 3.5 Add the tools `get_series_summary`, `get_file_sampling`, `set_grid_filter` and `get_python_path`; verify
      that `McpTools` registers 42 tools
- [x] 3.6 Update the tool descriptions to the new names and results, referencing other tools as `{{tool_name}}`;
      verify that every `{{...}}` reference in `mcp.tool` names a registered tool

## 4. Specs

- [x] 4.1 Add the "API" section and the recipes "Add an API operation" and "Add an MCP tool" to `spec/overview.md`,
      and the lock origin to its undo and locking notes; verify the section names the classes on disk

## 5. Verify

- [x] 5.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 5.2 If the `code-review` skill is available, invoke it (not the `code-review:code-review` plugin) on the
      uncommitted changes with this change's proposal and specs as the completeness reference, fix critical and
      major issues, and report the scores and any issues left open
