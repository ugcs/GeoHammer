# Tasks

## 1. Scripts behind the API

- [x] 1.1 Move `ScriptService` to `ScriptRunner`; verify that a run through MCP returns the output and the error of a
      script
- [x] 1.2 Remove the Python path operations of `Api` and the MCP tools `get_python_path` and `set_python_path`
- [x] 1.3 Keep derived values out of the description that `create_script` writes; verify that the created script is
      listed
- [x] 1.4 Reject hidden parameters in `ScriptService`; verify in the app that `run_script` returns the error
- [x] 1.5 Reject an embedded script run by an embedded script in `ScriptRunner`; verify in the app that the calling
      script gets an error and later embedded runs work

## 2. API for embedded scripts

- [x] 2.1 Add the `NDArray` methods `getNumbers` and `setNumbers` of `SeriesApi`, `getMarkIndices`, `addMarkIndices` and
      `removeMarkIndices` of `FileApi`; verify with `mvn -Dtest=AssemblersTest test`
- [x] 2.2 Pass `Api` and a `ValueRange` to embedded scripts and remove `GeoHammerApi`
- [x] 2.3 Rewrite `auto_time_lag_correction.py` and `uxo_anomaly_marker.py`; verify that the results equal those of the
      process versions on the same file

## 3. Specs

- [x] 3.1 Update `spec/overview.md`: the API of embedded scripts, one entry for the `api` package

## 4. Verify

- [x] 4.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 4.2 If the `code-review` skill is available, invoke it (not the `code-review:code-review` plugin) on the
      uncommitted changes with this change's proposal and specs as the completeness reference, fix critical and
      major issues, and report the scores and any issues left open; left open for now: `service.script` depends on
      `api`
