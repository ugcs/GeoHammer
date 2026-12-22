# Proposal

## Why

Embedded scripts (#1079) read and write open files through their own `GeoHammerApi`, while the app now has one internal
API (#1119) that MCP tools use. Two APIs for the same data mean two sets of rules for undo, errors and addressing.

## What Changes

- Embedded scripts get the app API as `script_context.api()`; `GeoHammerApi` is removed.
- The app API returns the marks of a file, and reads and writes series numbers and mark indices as numpy arrays.
- Running a script through the API rejects a value for a hidden parameter, and an embedded script cannot run another
  embedded script.
- **BREAKING** Embedded scripts no longer remove chosen rows, read row timestamps or save chosen rows to a file. No
  built-in script uses these operations; they can be added to the app API when a script needs them.
- The operations and the MCP tool that read and set the Python path are removed: the Python for scripts is not
  configurable.

## Capabilities

### New Capabilities

### Modified Capabilities

- `script-execution`: how embedded scripts write values, set marks and get the selected line; removal of row operations.
- `app-api`: marks are listed; hidden parameters and nested embedded runs are rejected.

## Non-goals

- Moving toolbar buttons or other built-in scripts to the API.
- Creating embedded scripts through MCP `create_script`.

## Impact

- `api.Api`, `api.service.MarkService`, `api.service.ScriptService`, `service.script`
- `scripts/auto_time_lag_correction.py`, `scripts/uxo_anomaly_marker.py`
- User scripts written for `GeoHammerApi` must be rewritten; it was never released.
