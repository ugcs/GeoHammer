# Tasks

## 1. Isolated bundled environment

- [x] 1.1 Add `PYTHONHOME` = runtime home and `PYTHONPATH` = empty string to `BundledPython`'s variables;
  verify with a `BundledPythonTest` case on the returned variables (they override inherited values, which a test
  cannot set in the JVM) and a `BundledPythonPackagesTest` case that a command with these variables runs on the
  bundled home
- [x] 1.2 Remove `PythonEnvironment` and `PythonExecutable`: `BundledPython` gives `createCommand(args)` and
  `getVariables()`, the pip options move to `PackageInstaller`;
  verify `mvn -o test -Dtest='BundledPython*Test,ScriptRequirements*Test,PackageInstaller*Test'` passes

## 2. One preparation path for all scripts

- [x] 2.1 Remove `ScriptDependenciesConfig`; make `ScriptDependencies`, `PackageInstaller`, `ScriptRequirements` and
  `ScriptImports` components over `BundledPython`; verify the context starts (`mvn -o test -Dtest='*ContextTest,Script*Test'`)
- [x] 2.2 Move preparation into `ScriptCoordinator`: inject `BundledPython` and `ScriptDependencies`, call
  `bundledPython.prepare(output)` before the file loop for every runtime and keep `ensureDependencies` per file as
  before; reduce
  `ScriptExecutor` to `execute` and remove `checkAvailable`/`getDependencies` from both executors; verify the script
  tests pass; a missing archive fails before dependencies are installed, since `prepare` throws first
  (`BundledPythonTest.missingArchiveFailsNamingIt`)
- [x] 2.3 Make `CommandLineScriptExecutor` start `bundledPython.getPath()` with the bundled variables plus
  `PYTHONPATH` = scripts folder only, and report `"3.12"` as the analytics Python version; add a unit test that a
  command-line test script runs on the bundled home and imports the shipped `script_utils`
  (`CommandLineScriptExecutorTest`)
- [x] 2.4 Take the undo snapshot in `ScriptCoordinator` around `execute` and remove the snapshot callback from
  `ScriptExecutor.execute` and `ScriptFileCopy.loadBack`; verify all tests pass

## 3. Remove the system Python

- [x] 3.1 Remove `PythonInterpreter` and `PythonVersion` and their usages; verify `grep -rn "PythonInterpreter\|PythonVersion" src`
  is empty
- [x] 3.2 Remove the Python executable from `PathSettings` and its field from `PathsTab`, and the `python` case from
  `PathSettingsTest`; verify `PathSettingsTest` passes and Settings → Paths shows only templates and scripts folders
- [x] 3.3 Remove `SetPythonPath` and its registration in `McpTools`; verify `grep -rn "set_python_path" src` is empty
  and the MCP tests pass
- [x] 3.4 Update `spec/overview.md` (Embedded Python / Threads: command-line scripts run on the bundled Python, one
  package folder) and the script-execution docs that mention choosing a Python; verify no mention of a system Python
  path remains (`grep -rni "python executable\|system python" spec openspec/specs`)

## 4. Built-in command-line scripts

- [x] 4.1 Run each of the 10 built-in command-line scripts (EchoNIMBUS sonar position correction, MagNIMBUS data
  correction, gradiometer and single-sensor depth/weight estimation, gradient calculation, UAWOS RSS processing, data
  decimation, Geosoft database export, MBES patch test route, swap OmniScan channels) on suitable demo data with the
  bundled Python; fix script code broken by numpy 2.5 / pandas 3 and record which scripts ran
  - Ran on `data/demo-csv.csv` with numpy 2.5.5 / pandas 3.1.2 (macOS arm64), no code changes needed: data
    decimation, MagNIMBUS data correction (pandas 4 deprecation warning for `dropna(inplace=True)` only), single-sensor
    depth/weight estimation (4 marks), gradient calculation and gradiometer depth/weight estimation (synthetic upper
    sensor column, 4 marks).
  - No demo data (SVLOG, RSS SEG-Y): EchoNIMBUS sonar position correction, UAWOS RSS processing, MBES patch test route,
    swap OmniScan channels; all their imports load on the bundled Python (`--help` runs).
  - Geosoft database export is Windows-only and imports `geosoft`, which is not in its requirements file; not run.

## 5. Verify

- [x] 5.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 5.2 Invoke the `code-review` skill on the uncommitted changes with this change's proposal and specs as the
  completeness reference, fix critical and major issues, and report the scores and any issues left open

## 6. Commands carry the isolated environment

- [x] 6.1 Move `CommandExecutor` to `util` and add the record `Command(args, variables)` with `withVariable`; replace
  the three `executeCommand` overloads with `execute(command, dir, output)`; migrate all callers including
  `AgentController` (decision 8)
- [x] 6.2 Make `createCommand(args)` return a `Command` with the isolated variables and remove `getVariables()`; the
  process executor adds `PYTHONPATH` with `withVariable`; verify `BundledPython*Test`, `CommandLineScriptExecutorTest`
  and `CommandExecutor` callers pass

## 7. Names state the role

- [x] 7.1 Rename without behavior change (decision 9): `BundledPython` → `PythonEnvironment`, `PythonRuntime` →
  `JepInterpreter`, `ScriptFileCopy` → `WorkingCopy` (`loadBack` → `loadInto`), `ScriptRequirements` →
  `RequirementsGenerator`, `CommandLineScriptExecutor` →
  `ExternalScriptExecutor`, `getConstraints` → `getConstraintsFile`, `replacesInput` → `isReplacingFile`, the interface
  `ScriptMetadataLoader` with `JsonScriptMetadataLoader` → one class `ScriptMetadataLoader`, and their tests; verify all tests pass

## 8. Dependency policy in one place

- [x] 8.1 Merge `PackageInstaller` and `ScriptImports` into `ScriptDependencies.install(script, output)` with one
  automatic `--force-reinstall` when a module does not import, and an error naming the module and the requirements
  file (decision 11); remove `reinstall` and the reinstall dialog
- [x] 8.2 Guard `install` with one lock for the environment; add tests: a broken package is repaired without a
  question, a wrong requirements file fails after one reinstall naming the module, two concurrent installs do not
  overlap
- [x] 8.3 Let the analyzer recognize local modules: put empty files named like the modules next to the script into
  its folder, and remove the filter of the generated requirements with its name normalization and package folders

## 9. Script description

- [x] 9.1 Replace `runtime` and `raw_input` in `ScriptMetadata` with `embedded`, remove `ScriptRuntime`, and add
  `ScriptSourceType.of(file, metadata)` (decision 10); use it in the coordinator snapshot and in `EmbeddedScriptExecutor`
- [x] 9.2 Update `auto_time_lag_correction.json`, `uxo_anomaly_marker.json` and `embedded_smoothing_test.json` to
  `"embedded": true`; verify `grep -rn '"runtime"\|raw_input' scripts src` is empty; add tests for
  `ScriptSourceType.of` on CSV, NMEA, GPR and sonar files

## 10. Coordinator

- [x] 10.1 `submit` returns `CompletableFuture<ScriptRunResult>` completed in one `finally` of the run; add `cancelRun(file)`
  and `getRunningScript(file)` (decision 12)
- [x] 10.2 Split the run into per-run (prepare, dependencies once, undo frame) and per-file steps (source type,
  snapshot, execute, reload, analytics); move the reload and the analytics event out of the executors (decision 13);
  verify one dependency check for "Apply to all" on three files

## 11. Clients without a listener

- [x] 11.1 Remove `ScriptRunListener`; `ScriptExecutionTool` and MCP `RunScript` use the future, `cancelRun` and
  `getRunningScript`; remove the latch in `RunScript`; verify cancelling from the panel and through MCP stops the run
  and the future completes only after it stopped

## 12. Packages

- [x] 12.1 Move the classes into `script`, `script.model`, `script.loader`, `script.env`, `script.source`,
  `script.execution` (decision 7); verify `env` and `source` do not import `execution`
  (`grep -rn "import com.ugcs.geohammer.service.script" src/main`)

## 13. Docs and verify

- [x] 13.1 Update `spec/overview.md` (Embedded Python: `embedded`, source type by file type, `PythonEnvironment`,
  `JepInterpreter`; Threads) to the new structure
- [x] 13.2 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 13.3 Invoke the `code-review` skill on the uncommitted changes with this change's proposal, design and specs as
  the completeness reference, fix critical and major issues, and report the scores and any issues left open
- [x] 13.4 Simplify `JepInterpreter` (decision 15): no stopping of a running embedded script, output passed line by
  line through `LineOutputStream`

## 14. Data API for embedded scripts

- [x] 14.1 Add `GeoHammerApi` with the data methods of `DataSource` addressed by file name and row range
  (decision 16); reduce `DataSource` to the file name and rows; pass the API in `ScriptContext`
- [x] 14.2 Switch `auto_time_lag_correction.py` and `uxo_anomaly_marker.py` to `script_context.api()`; remove the
  `DataSource` tests, the tests of the embedded scripts and the test script `embedded_smoothing_test`: they need a
  `FileManager`, whose constructor stays package-private

## 15. Script output in the coordinator

- [x] 15.1 Messages of preparing Python and installing dependencies go to `Status`; `prepare` takes no output
- [x] 15.2 `submit` takes no output: the coordinator shows each line in the status bar and returns the whole output in
  `ScriptRunResult.output()`; `ScriptExecutionTool` and MCP `RunScript` take it from the result (decision 12)

## 16. One runner class

- [x] 16.1 Replace `ScriptCoordinator` and `ScriptRun` with `ScriptRunner` (decision 12): the run is one method with
  locals; the nested `RunningScript` keeps only what other threads share; clients and tests use `ScriptRunner`
- [x] 16.2 Run each script run on a virtual thread that `RunningScript` creates before starting it instead of the
  shared executor; drop `bindThread`/`releaseThread` (decision 12)
- [x] 16.3 Stop the run at the first error, any `Throwable`; the runner returns `ScriptRunResult(isCancelled, error,
  output)` with the error text and the output up to it; the result always completes normally, only after the undo
  frame is pushed and the files are released, also on cancel (decision 12)
- [x] 16.4 Remove the error callback and `ScriptError`; the panel shows the error dialog or the success message from
  the result, MCP builds its text from the result; the runner has no UI (decision 12)
- [x] 16.5 Check required parameters in `ScriptRunner.submit` instead of both clients; match the file template in
  `ScriptMetadata.appliesTo` (case-insensitive) for the panel and MCP; keep the panel choices in `ScriptPreferences`
  with the same settings keys
- [x] 16.6 Simplify after the pre-release review: pick the executor by `embedded` without `supports`; validate the
  parameter declarations and values in one pass in `ScriptMetadata.validateParameters`, called only by `submit` (the
  panel and MCP no longer validate; the busy-file error comes from `submit` too); one bound check for INTEGER and
  DOUBLE and the range hint in `ScriptParameter`; one script selection method and one text field factory in the panel

## 17. Data API

- [x] 17.1 Name the row range `rowRange` in `GeoHammerApi` and `DataSource` (was `rows` and `lineRange`: it covers the
  whole file when no line is chosen) and `row_range` in the embedded scripts
- [x] 17.2 Name the API after series (`getSeries`, `readSeriesValues`, `addSeries`, `writeSeriesValues`,
  `SeriesDescription`); return and take Jep `NDArray`s of any numeric dtype; reject a file name shared by several open
  files and row indices that are not strictly increasing
- [x] 17.3 Add `readTimestamps`, `removeRows` (on the FX thread, then reload; marks, selection and lines follow) and
  `saveRows` (chosen rows of a CSV file with all columns and their marks)
- [x] 17.4 Switch `auto_time_lag_correction.py` and `uxo_anomaly_marker.py` to the new names without array conversions
- [x] 17.5 Run both scripts in the app after the API change; check `readTimestamps`, `removeRows` (marks, lines, Undo)
  and `saveRows` with a one-off script

## 18. macOS signing

- [x] 18.1 Sign every Mach-O file of the macOS archive with the Developer ID in `build-python-archive.sh` when
  `CODESIGN_IDENTITY` is set (the interpreter with hardened runtime and the app entitlements); set it in
  `python-archives.yml` only in the Pro repository
- [x] 18.2 Run `python-archives.yml` in Pro and commit the signed `macos-aarch64.zip` with the two other archives
- [ ] 18.3 Check that the first Pro release passes notarization and runs scripts (command-line and embedded) on a
  clean Mac

## 19. Review fixes

- [x] 19.1 Remove methods used only by tests: `PythonEnvironment.getArchive`, `getUserBase`; `isAvailable`,
  `currentArch`, `PYTHON_VERSION` and `ScriptMetadata.getLineIndex` become private; `DependencyImportException`
  keeps the module only in its message; tests skip on a missing archive through the `FileNotFoundException` of
  `prepare`
- [x] 19.2 Stop sending the Python version with the script analytics event
- [x] 19.3 Name the script by its display name in the exit code error
- [x] 19.4 Do not start a run when another script runs on any of its files; the error names the running script
- [x] 19.5 Restore the panel state for the shown file when a run ends (`refreshExecutionStatus`)
- [x] 19.6 Keep the script panel hidden for NMEA files

## 20. Third-party notices

- [x] 20.1 Remove `_dbm` from the archives: on Linux it embeds Berkeley DB, whose license requires shipping the source
  code; `dbm` and `shelve` fall back to `dbm.dumb`
- [x] 20.2 List the bundled Python components in `NOTICE.txt` and put their full license texts in
  `THIRD-PARTY-LICENSES.txt`, packaged next to `NOTICE.txt` in all three builds

## 21. Script runner on the shared executor

- [x] 21.1 Validate the parameters in the panel and in `run_script` instead of `ScriptRunner`
- [x] 21.2 Run scripts on the shared executor through `Tasks.submitCompletable`: the future gives the output or a
  `ScriptExecutionException` with the error and the output up to it; a cancel ends the run at once and frees its
  files; `RunningScript`, `ScriptRunResult` and `cancelRun` are removed
- [x] 21.3 Make `ScriptExecutor` an abstract class with a template `execute` that shows the output in the status bar,
  returns its tail and builds the `ScriptExecutionException` of a failed script; the runner keeps no output
- [x] 21.4 Name the two ways to run a script embedded and external: the description flag `embedded`,
  `EmbeddedScriptExecutor` and `ExternalScriptExecutor`

## 22. Archives in the repository

- [x] 22.1 Move the archives from `assembly/<os>/` to `assembly/python/`, the path the app looks up in the working
  folder and next to the jar; the installers put them under the same path, and the copy to `target/python/` is
  dropped
- [x] 22.2 Unpack the archive straight into `runtime/` and write its checksum last, so an interrupted unpacking
  is repeated on the next run; drop the temporary folder

## 23. After the push

- [ ] 23.1 Check the Python tests of the Windows CI run on the committed archives; if `jep.dll` does not find
  `python314.dll`, call `System.load(home/python314.dll)` in `JepInterpreter` before
  `MainInterpreter.setJepLibraryPath` (design, Open Questions)
- [x] 23.2 Merge all changes of #1079 into this change (the four archived on 2026-11-25, `embedded-script-sources` and
  `ship-embedded-python`): main specs back to `master`, one delta per capability from `master`, one proposal and
  design, their tasks below

## 24. Jep 4.4.0 and CPython 3.14

- [x] 24.1 Move to `org.ninia:jep:4.4.0` in `pom.xml` and to Jep 4.4.0, CPython 3.14.11 (python-build-standalone
  20261215) in `assembly/build-python-archive.sh`; `PythonEnvironment` uses Python 3.14; update `NOTICE.txt` and the
  Jep copyright in `THIRD-PARTY-LICENSES.txt`
- [x] 24.2 Build the macOS archive locally and run the tests on it
- [x] 24.3 Rebuild the three archives with the `python-archives` workflow in Pro (macOS signed with the Developer ID)
  and commit them to `assembly/python/`
- [x] 24.4 Replace the CPython section of `THIRD-PARTY-LICENSES.txt` with the license of CPython 3.14
- [x] 24.5 Name the file in `GeoHammerApi` and `DataSource` only by its absolute path (`path`); drop the lookup by
  file name

## 25. Before closing

- [x] 25.1 Decided with the user: MCP `run_script` progress shows only the elapsed time, without the last line of the
  script output that `master` showed; the output comes when the run ends

## Merged changes

The tasks of the changes merged into this one, done before the sections above, oldest first.

# Merged: embedded-python-prototype

## P1. Embedded Python on the developer machine

- [x] P1.1 Add `/python/*/` to `.gitignore` (prepared platform folders are not committed) and write
  `python/prepare-embedded-python.sh` as specified in design.md (pinned versions, SHA256 check, numpy, Jep build,
  rpath, ad-hoc signing, smoke check, `--force`); verify `bash -n` passes, the script stops with a clear message on a
  platform other than macOS arm64 and without a JDK 21 in `JAVA_HOME`, and `git status` lists the script but not a
  platform folder
- [x] P1.2 Run `python/prepare-embedded-python.sh` (downloads need the user's approval); verify it creates
  `python/macos-aarch64/`, its smoke check passes, and a second run without `--force` stops without changing the folder
- [x] P1.3 Add `black.ninia:jep:4.2.2` to `pom.xml`; verify `mvn compile` succeeds
- [x] P1.4 Add `BundledPython` (`@Component`): folder via `Resources.resolvePath("python")`, platform folder
  `<os>-<arch>`, `getHome`, `getPath`, `getJepLibrary`, `isAvailable`, with a constructor taking the root and
  the platform for tests; add `BundledPythonTest` for the macOS, Linux and Windows paths and a missing folder; verify
  the tests pass

## P2. Runtime selection and parameters

- [x] P2.1 Add `ScriptRuntime` (`PROCESS`, `EMBEDDED` mapped from `process`/`embedded`) and the nullable `runtime`
  field to `ScriptMetadata` with `runtime()` defaulting to `PROCESS`; add `JsonScriptMetadataLoaderTest` cases for a
  missing field, `embedded`, and an unknown value that leaves the script out; verify the tests pass
- [x] P2.2 Move `ScriptExecutor.resolveFileParams` to `ScriptMetadata.resolveParams(sgyFile, params)`, `resolveValue`
  to `ScriptParameter.resolveValue(sgyFile, givenValue)` and `resolveLineRange` to
  `ScriptMetadata.getLineRange(sgyFile, params)` without behavior change; verify existing script tests pass

## P3. Dependencies for either Python

- [x] P3.1 Add `PythonExecutable` (`getPath()`), implemented by `PythonInterpreter` and `BundledPython`; inject it
  instead of `PythonInterpreter` into `PackageInstaller`, `ScriptImports` and `ScriptRequirements`, and build two
  `ScriptDependencies` beans (`processScriptDependencies`, `embeddedScriptDependencies`) in
  `ScriptDependenciesConfig`; `ScriptCoordinator` picks one by the runtime; verify `CheckImportsTest` and `ScriptRequirementsTest` pass and, by reading the flow, that
  process scripts run the same commands as before

## P4. Script context and staged changes

- [x] P4.1 Add `ScriptChanges` (`putSeries`, `placeMarks`, `isEmpty`, `applyTo(csvFile, rowRange, model)` writing in place
  with `GeoData.addColumn`/`setValue`, NaN as null, replacing `FoundPlace` inside the range, `setUnsaved(true)`); add
  `ScriptChangesTest` with a real `CsvFile`: new column with unit, overwrite, NaN to empty, marks replaced only inside
  the range, a one-line range leaving other rows unchanged, empty changes keeping the file saved; verify the tests pass
- [x] P4.2 Add `ScriptContext` over a `CsvFile` and a row range: `getParams`, `listSeries` (name, unit, semantic),
  `getSeriesName`, `readSeries`/`readSeriesBySemantic` as `DirectNDArray` over a direct `DoubleBuffer` (NaN for empty), `listLines`,
  `listMarks`, `writeSeries`/`placeMarks` with length and range checks staging into `ScriptChanges`, `cancel`/`isCancelled`
  with read and write methods throwing `CancellationException` after cancel, `getChanges`; add `ScriptContextTest`
  for each, including an unknown column, a missing semantic and a wrong length; verify the tests pass

## P5. Embedded execution

- [x] P5.1 Add `PythonRuntime` (`@Component`): lazy platform thread `python`, one-time Jep setup (library path,
  Python home, stdout/stderr redirected to a stream that passes UTF-8 lines to the current run's output),
  `submit(scriptFile, context, output)` running `SharedInterpreter` + `set("script_context", …)` + `runScript`, and
  `@PreDestroy` shutdown; a `JepException` fails the `Future` with the Python message and writes one output line
  "message (script.py:line)" from the Python frames; add `PythonRuntimeTest` (skipped when the embedded Python is
  absent) for reading and writing a column, printed lines, an exception with its script line, cancel stopping a script at its next `script_context` call, a run after cancel,
  and record in design.md which `__name__` the script gets; verify the tests pass
- [x] P5.2 Add `EmbeddedScriptExecutor` (`@Service`): `checkFiles(files)` (all `CsvFile`, error naming the expected
  folder when `BundledPython` is not available) and `execute` with `metadata.getLineRange` or the
  whole file, `metadata.resolveParams`, `ScriptContext`, wait on `PythonRuntime`, `context.cancel()` when the wait is
  interrupted, `log.error` and rethrow on failure, after success
  `createSnapshot`, `applyTo`, snapshot to the caller and `Platform.runLater(() -> model.reload(csvFile))`; verify by
  reading the flow against the recipe in `spec/overview.md`
- [x] P5.3 In `ScriptCoordinator.runScriptOnFiles` for embedded scripts call `embeddedScriptExecutor.checkFiles(files)`
  before dependencies, skip `checkVersion()`, use `embeddedScriptDependencies` and call
  `EmbeddedScriptExecutor.execute`; the coordinator does not depend on `BundledPython`;
  verify by reading the flow that MCP `run_script` reaches the same branch and process scripts are unaffected
- [x] P5.4 Fail an embedded run whose file was changed while the script ran (`ScriptContext.isFileChanged`), without
  applying its changes; covered by `ScriptContextTest`

## P6. Test script

- [x] P6.1 Keep `scripts/embedded_smoothing_test.py`, `.json` and `_requirements.txt` (already in the working copy) and
  add a test (skipped when the embedded Python or scipy is absent) that runs it through `PythonRuntime` on the first
  2000 rows of `data/demo-csv.csv` loaded into a `CsvFile`, applies the changes and checks `TMI_median` (nT) and
  `Track_distance` (m) have one value per row without empty values, the distance grows monotonically, and the output
  has the row count and the track length; verify the test passes
- [x] P6.2 Run GeoHammer, open `data/demo-csv.csv`, run "Embedded Python test: smoothing and track distance" with TMI
  and 101; verify scipy is installed on the first run, the status bar shows the track length, `TMI_median` and
  `Track_distance` appear in the chart, and one Undo removes both

## P7. Documentation

- [x] P7.1 Update `spec/overview.md`: the `python` thread under Runtime → Threads, one line on `"runtime":
  "embedded"` scripts reading data through `script_context`, and the `python/` folder prepared by
  `python/prepare-embedded-python.sh`; verify the text matches the implemented names and keeps
  the overview to essentials

## P8. Verify

- [x] P8.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings; verify the build and
  all tests pass
- [x] P8.2 Invoke the `code-review` skill on the uncommitted changes with this change's proposal and specs as the
  completeness reference, fix critical and major issues, and report the scores and any issues left open

# Merged: embedded-python-user-packages

## U1. Bundled Python stays as shipped

- [x] U1.1 In `python/prepare-embedded-python.sh` write `constraints.txt` with `numpy==$NUMPY_VERSION` into the bundled
  Python folder and check it in the smoke check; verify `bash -n` passes
- [x] U1.2 Run `python/prepare-embedded-python.sh --force` (downloads need the user's approval); verify
  `python/macos-aarch64/` has `constraints.txt` and no scipy in its `site-packages`
- [x] U1.3 Add `getUserBase()`, `getUserSitePackages()` and `getConstraints()` to `BundledPython`, with the user root
  (`UserPaths.GEOHAMMER_PATH`) as a constructor parameter for tests; extend `BundledPythonTest` with the macOS, Linux
  and Windows user folders and the constraint path; verify the tests pass

## U2. Dependency chain with an environment

- [x] U2.1 Add the record `PythonEnvironment(PythonExecutable python, Map<String, String> variables, List<String>
  installOptions)`; make `PackageInstaller`, `ScriptImports` and `ScriptRequirements` take it instead of
  `PythonExecutable`, pass `variables` to every command and append `installOptions` to every `pip install`; build the
  process environment with no variables and options in `ScriptDependenciesConfig` and the embedded one in
  `BundledPython.createEnvironment()` (`PYTHONUSERBASE`, `PYTHONDONTWRITEBYTECODE`, `--user -c <constraints>`); verify `CheckImportsTest` and `ScriptRequirementsTest` pass
  and, by reading the flow, that process scripts run the same commands as before
- [x] U2.2 Add tests on the bundled Python (skipped when it is absent) with a temporary user base and `--no-index` in the
  install options: a requirements file asking for another numpy version fails and installs nothing; a requirements
  file asking for `numpy` succeeds without creating numpy in the user site; a module placed in the user site passes
  the import check with the embedded environment; verify the tests pass

## U3. Embedded interpreter sees the user folder

- [x] U3.1 Before each run `PythonRuntime` adds the user site of `BundledPython` with `site.addsitedir` when it is not on
  `sys.path`; add a `PythonRuntimeTest` case importing a module placed in a temporary user site; change the skip
  condition of `EmbeddedSmoothingTestScriptTest` to scipy in the user site; verify the tests pass
- [x] U3.2 Run GeoHammer, run the test script on a copy of `data/demo-csv.csv` with no packages in
  `~/.geohammer/python/macos-aarch64/`; verify scipy is installed there, no numpy is installed there,
  `python/macos-aarch64/` is unchanged, the script adds its columns, and a second run installs nothing

## U4. Documentation

- [x] U4.1 Update the Embedded Python line of `spec/overview.md` with the user package folder and the numpy pin; verify
  the text matches the implemented names and keeps the overview to essentials

## U5. Verify

- [x] U5.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings; verify the build and
  all tests pass
- [x] U5.2 Invoke the `code-review` skill on the uncommitted changes with this change's proposal and specs as the
  completeness reference, fix critical and major issues, and report the scores and any issues left open

# Merged: embedded-uxo-anomaly-marker

## M1. Script

- [x] M1.1 Keep a copy of the current `scripts/uxo_anomaly_marker.py` in the scratchpad for the equality check (2.2)
- [x] M1.2 Add `"runtime": "embedded"` to `scripts/uxo_anomaly_marker.json`; keep parameters, templates and requirements
  (numpy, pandas, scipy)
- [x] M1.3 Rewrite `scripts/uxo_anomaly_marker.py` for `script_context`: parse parameters from `getParams()`, read the
  column and the coordinate columns named by the parameters, make `markExtremes` and `cluster_by_radius_2d` take
  arrays with the algorithm lines unchanged; drop argparse, `script_utils` and file IO
- [x] M1.4 Write `Marked_Anomaly_Amplitude` (NaN outside anomalies), `Auto-Marked` (previous XOR changed marked state)
  and the marks (union with `listMarks()`, or only anomalies with `clear-marks`); print the number of anomalies

## M2. Tests and checks

- [x] M2.1 Add `UxoAnomalyMarkerScriptTest`: a generated CSV file with a flat TMI line, two bumps closer than the radius
  and one far bump, one existing mark and an existing `Auto-Marked` column; run through `PythonRuntime`, apply the
  changes and check marked rows, amplitudes and `Auto-Marked` with "Override existing marks" off and on, and a run
  with no anomalies. Skip when the embedded Python, scipy or pandas is not available
- [x] M2.2 Compare once with the process version: run the saved old script with the bundled interpreter on a copy of a
  MagNIMBUS CSV file and the new script on the same file, and check that marked rows and amplitudes are equal
- [x] M2.3 Check once that a file saved after the run has `Auto-Marked` and `Marked_Anomaly_Amplitude` as plain 0/1
  and numbers, and the `Mark` column set at the anomaly rows

## M3. Verify

- [x] M3.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] M3.2 Invoke the `code-review` skill on the uncommitted changes with this change's proposal and specs as the
  completeness reference, fix critical and major issues, and report the scores and any issues left open

# Merged: embedded-auto-time-lag

## A1. Script

- [x] A1.1 Keep a copy of the current `scripts/auto_time_lag_correction.py` in the scratchpad for the equality check (2.2)
- [x] A1.2 In `scripts/auto_time_lag_correction.json` add `"runtime": "embedded"` and remove the `line-column` parameter;
  set `scripts/auto_time_lag_correction_requirements.txt` to `numpy`
- [x] A1.3 Rewrite `main` for `script_context`: parameters from `getParams()`, series and coordinates with
  `readSeries`, file line ranges from `split_runs(listLines())`; remove argparse, `script_utils`, pandas and the column
  lookup helpers; leave the estimation code unchanged
- [x] A1.4 Write `<base>_LAG` with `writeSeries` (NaN past line ends, unit of the source series) and turn every
  `Error:` exit into `raise RuntimeError` with the same message

## A2. Tests and checks

- [x] A2.1 Add `AutoTimeLagScriptTest`: a generated serpentine survey with Gaussian anomalies, one file line per survey
  line and a known lag; check the estimate within 4 rows, `TMI_LAG` values, empty values past line ends and unit nT;
  a noise-only file fails with "cannot be determined reliably" and leaves no changes. Skip when the embedded Python is
  not available
- [x] A2.2 Compare once with the process version on copies of the demo CSV and the QuSpin survey
  `2023-07-06-12-38-33-quspin.csv`: printed estimate, uncertainty and `_LAG` values equal; run the new version in the
  app through MCP and check that no package is installed

## A3. Verify

- [x] A3.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] A3.2 Invoke the `code-review` skill on the uncommitted changes with this change's proposal and specs as the
  completeness reference, fix critical and major issues, and report the scores and any issues left open

# Merged: embedded-script-sources

## E1. Data source over SgyFile

- [x] E1.1 Rename `ScriptContext` to `DataSource`: constructor takes `SgyFile`, params and the cancel flag are removed;
  `ScriptChanges.applyTo` takes `SgyFile`. Rename `ScriptContextTest` to `DataSourceTest`, drop the params and cancel
  cases. `DataSourceTest` and `ScriptChangesTest` pass.
- [x] E1.2 Add a `DataSourceTest` case on a meta file (a `SonarFile` or `TraceFile` with meta rows built in the test):
  it reads a column and lines, writes a column and places marks, and `ScriptChanges.applyTo` applies them. The test
  passes.

## E2. Typed parameters and the new context

- [x] E2.1 Add `ScriptParams` built from the metadata and the resolved string map: INTEGER/LINE_INDEX → `Integer`,
  DOUBLE → `Double`, BOOLEAN → `Boolean`, everything else and undeclared names → `String`, empty values left out;
  `get(name)` returns null for a missing name. `ScriptParamsTest` covers every type, an empty optional value and an
  undeclared name.
- [x] E2.2 Add the new `ScriptContext` (`getSources()`, `getParams()`), the sealed `ScriptSource` and
  `record RawSource(String path)`; `DataSource` implements `ScriptSource`. Compiles.
- [x] E2.3 Switch `PythonRuntime` and `EmbeddedScriptExecutor` to the new context with one `DataSource`; drop the
  `CsvFile` parameter and the cast in `ScriptCoordinator`. Update `PythonRuntimeTest` to the new API and add a case
  that the script gets Python `int`, `float`, `bool` and `str` from `getParams().get(...)`. The test passes.

## E3. Bundled scripts on the new API

- [x] E3.1 Move `embedded_smoothing_test.py`, `uxo_anomaly_marker.py` and `auto_time_lag_correction.py` to
  `getSources()[0]` and `getParams().get(...)` and remove their string parsing. `EmbeddedSmoothingTestScriptTest`,
  `UxoAnomalyMarkerScriptTest` and `AutoTimeLagScriptTest` are updated and pass.

## E4. Raw input

- [x] E4.1 Move `createTempFile`, `copy` and `applyResult` from `ScriptExecutor` into a new `ScriptFileCopy` component
  (`create(SgyFile, lineRange)`, `loadBack(SgyFile, File, onSnapshot)`) without changing their behavior;
  `ScriptExecutor` uses it. Existing script tests pass.
- [x] E4.2 Add `raw_input` to `ScriptMetadata` (default false). `JsonScriptMetadataLoaderTest` covers a description
  with and without it.
- [x] E4.3 In `EmbeddedScriptExecutor`, for `rawInput` create the copy, run with one `RawSource`, call `loadBack` when
  `replacesInput()`, and delete the copy in `finally`. Tests: a script gets the path of the copy through `RawSource`
  and rewrites it (`PythonRuntimeTest`); `ScriptFileCopyTest` covers a copy of the whole file, a copy of one line and
  deleting the copy. Loading back is the moved process-script code and needs the FX toolkit, so it is not unit tested.

## E5. Cancellation

- [x] E5.1 In `PythonRuntime`, record the current run's `Future` and Python thread ident; add `interrupt(run)` that
  calls `PyThreadState_SetAsyncExc(ident, KeyboardInterrupt)` from a short-lived `SharedInterpreter` on a new platform
  thread, only for the current run; turn the `JepException` of an interrupted run into `CancellationException`
  without an error output line.
- [x] E5.2 `EmbeddedScriptExecutor` calls `interrupt(run)` on `InterruptedException` and never applies changes of an
  interrupted run. Replace the cooperative cancel case in `PythonRuntimeTest` with: a busy Python loop stops within
  a second after `interrupt`, the next run completes, and an interrupt after a run ended has no effect on the next
  run. Tests pass.

## E6. Specs and docs

- [x] E6.1 Update `spec/overview.md`: the embedded Python paragraph describes `script_context` as sources and typed
  parameters, raw input, and cancellation by interrupting the Python thread.

## E7. Model refinements

- [x] E7.1 Remove the file version check from `DataSource` (`fileVersion`, `isFileChanged`) and from
  `EmbeddedScriptExecutor.applyChanges`; drop `DataSourceTest.detectsFileChangedAfterStart`. Script tests pass.
- [x] E7.2 `DataSource` keeps the file and the row range and collects marks on each `listMarks()` call instead of
  copying them in the constructor, so marks are read live like series. `DataSourceTest` passes.
- [x] E7.3 Remove `ScriptChanges`: `writeSeries` and `placeMarks` write to the file at once (`DataSource` takes the
  `Model` for the marks). `EmbeddedScriptExecutor` takes the snapshot before the run and, when the file version
  changed, hands it to the undo frame and reloads the file in every outcome. `ScriptChangesTest` cases move to
  `DataSourceTest`; script tests drop `getChanges().applyTo`. Tests pass.
- [x] E7.4 Remove `getSeriesName` and `readSeriesBySemantic` from `DataSource`; `embedded_smoothing_test.py` finds the
  latitude and longitude columns by semantic through `listSeries()`. `DataSourceTest` and
  `EmbeddedSmoothingTestScriptTest` pass.
- [x] E7.5 Rename the `DataSource` API to column terms: `listSeries` → `getColumns`, `readSeries` →
  `getColumnValues`, `writeSeries` → `setColumnValues`, `listLines` → `getLineIndexes`, `listMarks` → `getMarks`,
  `placeMarks` → `setMarks`, `ScriptSeries` → `ScriptColumn`; update the three embedded scripts and the tests. Tests
  pass.
- [x] E7.6 Make get/set pairs symmetric: `addColumn(header, unit)` creates a column or sets its unit,
  `setColumnValues(header, values)` writes an existing column only, `getMarks()` returns `int[]`; update the three
  embedded scripts and the tests. Tests pass.
- [x] E7.7 Name the data calls for scripts `read`/`write`: `readColumnValues`, `writeColumnValues`, `readLineIndexes`,
  `readMarks`, `writeMarks`; `getColumns` and `addColumn` keep their names. Update the scripts and the tests. Tests
  pass.
- [x] E7.8 Make `ScriptContext` a record (`sources()`, `params()`) and move the conversion of a parameter value to its
  type into `ParameterType.parse`; update the scripts, the tests, the proposal and the design. Tests pass.
- [x] E7.9 Remove `ScriptParams`: `ScriptContext.params()` is an unmodifiable `Map<String, Object>` built by
  `ScriptMetadata.parseParams`; `ScriptParamsTest` becomes `ScriptMetadataTest`. Scripts are unchanged. Tests pass.
- [x] E7.10 In `ScriptMetadata`, rename `resolveParams`/`parseParams` to `resolveParameters`/`parseParameters` and make
  `findParameter` private. Tests pass.
- [x] E7.11 In `EmbeddedScriptExecutor`: `checkAvailabilityPython(files)` becomes `checkPythonAvailable()`, the data
  source run moves to `executeOnRows`, the dead null-snapshot branch is removed, and the user values and the typed
  parameters get the names `values` and `params`. Tests pass.
- [x] E7.12 Add the `ScriptExecutor` interface (`checkAvailable`, `getDependencies`, `execute`); the process executor
  becomes `CommandLineScriptExecutor`, `EmbeddedScriptExecutor` implements it, and each executor gets its own
  dependencies bean. `ScriptCoordinator` picks the executor by a switch over `runtime` and loses the `embedded` flag
  and `PythonInterpreter`. The `runtime` value `process` becomes `command_line`. Tests pass.

## E8. Verify

- [x] E8.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings.
- [x] E8.2 If the `code-review` skill is available, invoke it (not the `code-review:code-review` plugin) on the
  uncommitted changes with the change's proposal and specs as the completeness reference, fix critical and major
  issues, and report the scores and any issues left open.

# Merged: ship-embedded-python

## S1. Build script

- [x] S1.1 Move `python/prepare-embedded-python.sh` to `assembly/build-python-archive.sh` and extend it:
  - map `uname` to `macos-aarch64`, `linux-x86_64` or `windows-x86_64` and the python-build-standalone triple;
  - pick `shasum` or `sha256sum`;
  - build Jep per platform: macOS as today; Linux with `LDFLAGS=-Wl,-rpath,$ORIGIN/../../..`; Windows with MSVC.

  Running it on macOS still produces a home where `import jep` works.
- [x] S1.2 Make the script finish the archive:
  - remove numpy, setuptools, wheel, `_distutils_hack`, Tcl/Tk, `tkinter`/`_tkinter`, `idlelib`, `turtledemo`,
    `lib2to3`, `pydoc_data`, `ensurepip`, `__pycache__`, the console-script wrappers and all symbolic links;
  - write `constraints.txt` with `numpy>=2.5,<3`;
  - pack the home into `assembly/dist/<platform>.zip` with Python's `zipfile`;
  - add `assembly/dist/` to `.gitignore`.

  Check on macOS: the archive is about 25 MB and holds no numpy and no `tcl`/`tk` folders.

## S2. Unpacking in the application

- [x] S2.1 Change `BundledPython`:
  - take the archive path and the user Python folder;
  - home `~/.geohammer/python/<platform>/runtime/`, user base unchanged;
  - look up the archive as `python/<platform>.zip` through `Resources.resolvePath`;
  - `getPath()` returns `bin/python3.12` on macOS and Linux.

  Update `BundledPythonTest` for the new paths. Tests pass.
- [x] S2.2 Add `BundledPython.prepare(Consumer<String> output)`:
  - compare the archive's SHA-256 with `runtime/.archive-sha256`;
  - on a difference, write a progress line, unpack into `runtime.tmp-<random>/` (rejecting entries outside the
    folder), set the executable bit on `bin/*` outside Windows, write the marker and replace `runtime/`;
  - delete leftover `runtime.tmp-*` first;
  - guard with a `ReentrantLock` and remember the result for the session.
- [x] S2.3 Write unit tests for `prepare`. Use a small ZIP built in the test and temporary folders. Cases:
  - the first call unpacks and writes the marker;
  - a second call unpacks nothing;
  - a changed archive replaces `runtime/` and keeps a file in the user base;
  - a leftover `runtime.tmp-*` and a `runtime/` without the marker are replaced;
  - an entry outside the folder is rejected;
  - files in `bin/` are executable (skipped on Windows);
  - a missing archive fails with an error naming `python/<platform>.zip`.

  Tests pass.
- [x] S2.4 `EmbeddedScriptExecutor.checkAvailable` takes the run's output consumer, calls `bundledPython.prepare(output)`
  and then checks `isAvailable()`; `ScriptCoordinator` passes `recent.capture()`. Tests still pass.
- [x] S2.5 Move the Python tests to the archive: `PythonRuntimeTest`, `EmbeddedSmoothingTestScriptTest`,
  `UxoAnomalyMarkerScriptTest`, `AutoTimeLagScriptTest` and `BundledPythonPackagesTest`.
  - They call `prepare` instead of reading `python/macos-aarch64`.
  - They install numpy into the user base through `PackageInstaller` with the archive's constraints when it is
    missing.
  - `BundledPythonPackagesTest` checks the new numpy rules: `numpy==1.26.0` fails with output naming numpy, and
    `numpy` installs a version within `>=2.5,<3`.

  With the macOS archive built by task 1.2 at `assembly/macos/macos-aarch64.zip`, the tests pass.

## S3. Workflow and archives

- [x] S3.1 Add `.github/workflows/python-archives.yml`:
  - triggers: `workflow_dispatch`, and `push` filtered on `assembly/build-python-archive.sh` and the workflow file;
  - no repository gate;
  - matrix `macos-latest`, `ubuntu-22.04`, `windows-latest`;
  - steps:
    1. Liberica JDK 21;
    2. the build script with `shell: bash`;
    3. upload `assembly/dist/<platform>.zip`.

  Check: the workflow file passes `actionlint` if available, otherwise a YAML parse.
- [x] S3.2 The user pushes a branch with only the build script and the workflow, downloads the three archives from the
  run and commits each as `assembly/<os>/<platform>.zip`. Done when the three archives are in their `assembly/` folders. Once the code is
  pushed with them, the regular CI runs the Python tests on each platform. If the Windows tests fail because
  `python312.dll` is not found, do task 3.3.
- [x] S3.3 Moved to task 23.1: the Windows CI has not run the Python tests on the archives yet.

## S4. Packaging

- [x] S4.1 Pack `assembly/<os>/${platform.suffix}.zip` into the application as `python/${platform.suffix}.zip`, and copy
  the three archives into `target/python/` in every build for runs from the source tree:
  - Windows: a resource in `stage-installer-input`;
  - Linux: a `fileSet` in `assembly/linux/zip.xml`;
  - macOS: a `copy-python` exec step.

  Check: `mvn -o clean install -P macos-build` leaves `target/installer/input/python/macos-aarch64.zip`, and the built
  `.app` contains it.

## S5. Specs and docs

- [x] S5.1 Update `spec/overview.md`:
  - the embedded Python paragraph: shipped as `python/<platform>.zip`, unpacked into
    `~/.geohammer/python/<platform>/runtime/` on the first embedded run, numpy from script requirements within
    `>=2.5,<3`;
  - the build script `assembly/build-python-archive.sh`: three platforms plus the archives workflow;
  - drop "macOS arm64 only" and "numpy stays pinned to the bundled version".

## S6. Verify

- [x] S6.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings.
- [x] S6.2 If the `code-review` skill is available, invoke it (not the `code-review:code-review` plugin) on the
  uncommitted changes with the change's proposal and specs as the completeness reference, fix critical and major
  issues, and report the scores and any issues left open.
