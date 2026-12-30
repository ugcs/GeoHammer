## Why

The API reference that embedded Python code and agents read (`Api.getApiReference`, #1079) is a hand-written
Markdown resource. It is kept in step with `Api` by hand, lists only part of the public operations without saying
which are left out on purpose, and lacks details that today live only in MCP tool descriptions. Most MCP tools may be
dropped in favour of `run_script_code`, so the reference has to carry that knowledge by itself.

## What Changes

- The reference is built from the code: `@ApiDoc` holds the description of each API class, each public operation,
  each type of `api.domain` and its fields, `@ApiParam` and `@ApiReturn` the descriptions of the arguments and of
  the result that need one; names, argument names and types, result types and optional values are read from the code
  and cannot differ from it.
- Every operation is described in one structure, close to a numpy docstring: the way to call it, one sentence, a
  longer description with what the operation fails for, the arguments and the result that need a description. A
  type is described the same way, with every field and every value of a fixed set.
- The reference covers every public operation of `Api`, `FileApi`, `SeriesApi` and `ScriptApi` and every type they
  take or return. The operations of each of them are a plain list in the order of their names; the types follow in
  the order of their names.
- The general rules for Python code (`script_context`, calling conventions, arrays, empty values, undo, the example)
  are the description of the API entry point, which comes first in the document.
- The descriptions take over what only MCP tool descriptions state now: units, limits, what an operation is rejected
  for, which changes add undo frames, how CSV import matches rows and columns, how a time lag shifts values. They stay
  short: guidance on when an agent should use a tool is not moved.
- An argument that accepts no value is declared optional in the code, so the reference shows it as optional.
- The reference describes stored scripts of the embedded format only: what a script that runs inside the app gets.
  The command-line format is legacy: its contract is removed from the reference and from the descriptions of the
  MCP script tools, and `create_script` stores an embedded script. `ScriptSchema` says whether a script is embedded.
- The reference states how Python code is run (Python version, packages, globals, locks, cancelling) and how
  Python values convert, and has examples for the common tasks. `GridSummary` holds the bounds of the grid, which
  drawing a part of the grid needs.
- The stored resource `api-reference.md` is removed.
- `Api.getApiReference` and the MCP tool `get_api_reference` keep their names.

## Non-goals

- Removing MCP tools or changing the server instructions; of the tool descriptions only those of the script tools
  and of the grid summary change.
- Changing what any other API operation does.
- Moving agent guidance (when to call a tool, how to save context) into the reference.
- Removing the legacy command-line format from the app: stored scripts of that format are still listed and run.
- A stored copy of the generated reference in the repository.
- Documentation for Java callers (Javadoc).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-api`: new requirements that the API provides a reference of itself, what the reference lists for every
  operation and type, how it is ordered, and what it states about calling the API from Python code; the description
  of a script says whether it is embedded, and the summary of a grid holds its bounds.
- `mcp-tools`: `create_script` stores an embedded script and the script tools no longer describe the command-line
  format; the grid summary holds the bounds of the grid.
- `script-execution`: brought in line with the runtime the reference describes, with no change of code: an embedded
  script works with the open file through the app API on every file type and gets no copy of it, scripts run at the
  same time and can run other scripts, and every changing call of an embedded script is its own undo frame. The
  `app-api` requirements on running a script and on undo follow, and running Python code that is not stored gets a
  requirement.
- `uxo-anomaly-marker`: a run is undone by two Undos, one for each column it writes, instead of one.

## Impact

- `api/ApiDoc`, `api/ApiParam`, `api/ApiReturn` — new annotations.
- `api/service/ApiReferenceService` — new service that builds the reference, with the inner class `Markdown` that
  writes the document; `Api.getApiReference` delegates to it.
- `api/Api` (with `FileApi`, `SeriesApi`, `ScriptApi`) and all types of `api/domain` — annotated; `@Nullable` added to
  arguments that accept no value.
- `src/main/resources/api-reference.md` — removed.
- `mcp/tool/GetApiReference` — unchanged behavior, returns the generated text.
- `api/domain/ScriptSchema` (`embedded`), `api/domain/GridSummary` (`bounds`), `api/Assemblers`,
  `mcp/McpAssemblers` — the two new fields.
- `mcp/tool/CreateScript`, `RunScript`, `ListScripts`, `BuildGrid` — descriptions; `CreateScript` stores an embedded
  script.
- `spec/overview.md` — API section and the "Add an API operation" recipe.
- Tests: cases in `JepInterpreterTest` for what the reference says about Python values (a function as a `Callable`,
  a list, a dict, a byte array, a copied numpy array, Python exceptions for Java ones, globals of a run).
