## Why

Every MCP tool reached into the model, the charts and the services on its own: each one resolved the open file,
checked its arguments, took undo snapshots and built its JSON result in its own way. The same operations are now
needed a second time, by Python scripts embedded in the app (JEP, #1079), and a script cannot go through JSON tools.
The app needs one library of its operations that both callers share, so that an operation behaves the same whoever
calls it (#1119).

## What Changes

- The app operations that agents use become one API: files, lines, marks, series, grids, GPR samples, images,
  scripts and undo. An open file is addressed by its file name or absolute path, a series by its name, a script by
  its file name. Arguments and results are text, numbers and plain records, so that a script can call the API the
  way a tool does.
- MCP tools become thin: a tool converts its arguments, calls one API operation and returns the result as JSON.
  Locking, the check for a file changed by somebody else and undo ownership stay in the MCP layer, built on the API.
- The right to undo follows the caller: a modification made while a caller holds a file carries the caller's name,
  and a caller undoes only its own last modification. Agents could already undo only their own changes; the rule
  now lives in the API instead of the MCP session.
- **BREAKING** MCP tools are renamed after the API operations they call:

  | Before | After |
  |---|---|
  | `get_file_info` | `get_file_summary` |
  | `read_series` | `get_series_values` |
  | `read_data` | `get_decimated_series_values` |
  | `write_series` | `set_series_values` |
  | `apply_filter` | `filter_series` |
  | `place_marks`, `clear_marks` | `add_marks`, `remove_marks` |
  | `merge_lines` | `merge_line_with_next` |
  | `delete_line` | `remove_line` |
  | `cut_to_lines` | `crop_to_ranges` |
  | `crop_by_region` | `crop_to_polygon` |
  | `run_gridding` | `build_grid` |
  | `estimate_gridding_params` | `estimate_grid_params` |
  | `get_gpr_info` | `get_gpr_summary` |
  | `read_traces` | `get_decimated_gpr_samples` |
  | `get_script` | `get_script_code` |

- New MCP tools: `get_series_summary`, `get_file_sampling`, `set_grid_filter`, `get_python_path`.
- **BREAKING** MCP results change shape: keys are snake_case (`sample_interval_nanos`, `read_only`, `num_values`),
  and a tool that changes a file, a series or GPR samples returns the summary of what it changed, the same summary
  the matching get tool returns, instead of a text message.

## Non-goals

- Embedded Python itself: passing the API to scripts, the script context and the bundled interpreter belong to
  #1079.
- Moving toolbar buttons and tool panels to the API: they keep calling services directly.
- New app features: every API operation existed as an MCP tool or a UI action before, except the read-only
  summaries listed above.
- The MCP transport: sessions, progress notifications, cancellation and timeouts are unchanged and stay unspecified.
- Compatibility aliases for the old tool names and result keys.
- Addressing one of two open files that share a file name by the name alone.

## Capabilities

### New Capabilities

- `app-api`: the operations of the app that a caller other than the user (an agent, later a script) can run, and
  the rules they share: how files, series, lines and scripts are addressed, when an operation is complete, which
  changes can be undone and by whom, and what is rejected.
- `mcp-tools`: how the API operations are offered to agents as MCP tools: tool names, result shape, read limits,
  one call per file at a time, the rejection of writes to a file changed by somebody else, and undo.

### Modified Capabilities

- `gpr-time-scale`: the GPR summary tool is `get_gpr_summary` and reports the sample time under
  `sample_interval_nanos`.
- `usage-analytics`: the filter tool named in the MCP scenario is `filter_series`.

## Impact

- New package `api`: `Api` with `FileApi`, `SeriesApi`, `ScriptApi`; `Assemblers`; `api.domain` records and enums;
  `api.service` (`FileService`, `SeriesService`, `MarkService`, `CsvService`, `GprService`, `ImageService`,
  `ScriptService`).
- `mcp`: `McpTools`, `McpTool`, `McpSession`, `McpServer`, new `McpAssemblers`, every tool in `mcp.tool` (renamed,
  rewritten over `Api`); `ScriptTool` removed.
- `format.SgyFile` (lock origin), `model.undo.UndoFrame` and `UndoModel` (frame origin, undo by origin), `Model`,
  `service.survey` (`SurveySampling`, `SurveyService`), `util.Tasks`, `view.Views`.
- Agents: prompts, saved instructions and client allow-lists that name the old tools or read the old keys stop
  working and need the new names.
- `spec/overview.md`: new API section, two recipes, undo and locking notes.
