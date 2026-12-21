# Design

## Context

This change takes in all OpenSpec changes of issue #1079 on this branch, none of them released: the embedded Python
prototype, packages of embedded scripts in the user folder, the moves of UXO Anomaly Marker and Auto Time Lag
Correction to embedded runs, `embedded-script-sources` and `ship-embedded-python`. On `master` every script runs as a
process:

- **Command-line scripts** ran the system Python found by `PythonInterpreter`: the path saved in `PathSettings`
  (Settings → Paths, MCP `set_python_path`) or `python3`/`python` on `PATH`, checked for a minimum of 3.8, with
  `PYTHONPATH` = scripts folder + inherited `PYTHONPATH`. Their packages went into the system Python.

`CommandExecutor` started processes with the inherited environment plus the given variables (`putAll`), so a
`PYTHONHOME` or `PYTHONPATH` of the user environment leaked into every Python command.

**Checked during exploration:**
- **No Jep binaries anywhere.** PyPI has only source archives (`jep-<version>.tar.gz`), GitHub releases have only jars
  and sources, and conda-forge builds only linux-64 against conda's Python. On a clean Windows `pip install jep` fails with
  "Please set the environment variable JAVA_HOME".
- **Jep runs without numpy.** Jep built with numpy present runs when numpy is removed; passing an array then throws a
  `JepException`, which can be caught. With numpy in the user site, arrays arrive as `ndarray`.
- **Linux users.** Analytics of the last months show 10 Linux users, all on kernel 6.8 or later (Ubuntu 24.04+, glibc
  2.39+) or Arch.
- **Repositories.** `pom.xml`, `assembly/` and `.github/` are identical in the public and Pro repositories. Workflows
  choose where they run with `if: github.repository == ...`.

Decisions 7–14 describe the target structure of the script code; decisions 1–6 were implemented first and are updated to its names.
Decisions 20–30 come from the merged changes; their implementation-only details live in the code.

## Goals / Non-Goals

**Goals:**
- Every script works in every release build without a compiler, a JDK or a system Python on the user machine.
- Command-line scripts, their dependency installs and the requirements analysis use the bundled Python only.
- One package folder and one numpy range for all scripts.
- Remove every way to select or check a system Python.
- Embedded scripts on every file type, with one Python API.
- The archives can be rebuilt by one workflow run and are tested by the regular CI once committed.

**Non-Goals:**
- Building the archives during release builds.
- Changing the command-line data flow (temporary copy, arguments, loading back) or script code.
- Moving command-line scripts to the embedded runtime.
- A fallback to the system Python, or offline package installs.

## Decisions

### 1. Preparing Python belongs to the runner, not to executors

`ScriptRunner` gets the bundled Python (`PythonEnvironment`) and the single `ScriptDependencies` injected.
Before the file loop, in the same background task, it calls `prepare(output)` for every runtime, then installs the
dependencies, then
`execute` per file (dependencies were first kept per file; decision 13 checks them once per run). `ScriptExecutor` keeps only `execute`; `checkAvailable` and `getDependencies` are removed from the
interface and both executors.

*Why:* both runtimes now need the same preparation; leaving it in each executor duplicates it and keeps a method that
only one implementation would use differently. *Alternative:* keep `checkAvailable` in both executors calling the same
`prepare` — rejected as duplication with no variation.

### 2. Dependency classes are plain components over the bundled Python

`ScriptDependenciesConfig`, its two `ScriptDependencies` beans, the former `PythonEnvironment` record and
`PythonExecutable` are removed. The dependency classes become `@Component`s with the bundled Python and
`CommandExecutor` injected, so the requirements analysis also runs on the bundled Python. The bundled Python (now
`PythonEnvironment`, decision 9) gives `createCommand(args)`, which returns a `Command` with the isolated variables
(decision 8); the pip options (`--user`, the numpy constraints) live in `ScriptDependencies` (decision 11).

*Why:* the config and the old record existed to pick one of two Pythons. With one Python they only restated the
bundled Python and made every dependency call go through one more link.

### 3. Isolation from the user environment

The `Command` from `PythonEnvironment.createCommand` carries `PYTHONHOME` = runtime home and `PYTHONPATH` = empty
string next to `PYTHONUSERBASE` and `PYTHONDONTWRITEBYTECODE`. Because `CommandExecutor` applies variables with
`putAll`, these overwrite inherited values for pip, pipreqs and script processes.

`ExternalScriptExecutor` adds `PYTHONPATH` = the scripts folder only (`scriptPaths.getScriptsPath()`, so the shipped
`script_utils` is importable) with `command.withVariable`. The inherited `PYTHONPATH` is no longer appended.

*Why not `-I`/`-E`:* `-E` also drops `PYTHONUSERBASE`, and `-I` disables the user site that holds the packages.

### 4. Analytics version

The process run reports the bundled version as a constant (`"3.12"`) in `createScriptExecutionStartedEvent`; the
embedded run keeps `"embedded"`, so the two runtimes stay distinguishable. The event is still sent once per file
(decision 13).

### 5. Removals

- `PythonInterpreter`, `PythonVersion`, `PythonExecutable`.
- `PathSettings.getPythonExecutable`/`setPythonExecutable` and the `python` key; the saved value stays in the settings
  file and is ignored (explicit decision: no migration code for a value nobody reads).
- The Python executable field in `PathsTab`.
- `SetPythonPath` and its registration in `McpTools`.
- The `storesPythonExecutable` case and the `python` group setup in `PathSettingsTest`.

### 6. The undo snapshot is taken by the runner

`ScriptRunner` takes the snapshot of each file before `execute` and keeps it for the run's undo frame when the
file version changed, even after an error; otherwise it discards it. A GPR file whose copy is loaded back
(`isReplacingFile()`) gets a snapshot with its raw traces; every other file gets `SgyFile.createSnapshot()` (rows for
CSV, meta for formats with meta). A sonar file loaded back keeps its new packets on Undo until `SonarFile` can take a
snapshot of them. `execute` and `TemporaryCopyService.loadBack` have no snapshot callback.

*Why:* the snapshot is a result of the run, and the callback was threaded through three methods to decide in each
whether it goes to undo. *Trade-off:* for a copy loaded back the snapshot is now taken before the run, not right before
loading back, so Undo also reverts edits the user made to the file while the script ran.

### 7. Packages with one-way dependencies

The script code is split into `script` (`ScriptRunner`), `script.model` (`ScriptMetadata`, `ScriptParameter`,
`ScriptExecutionException`, `ScriptSourceType`, `ScriptValidationException`: data shared by the packages and clients),
`script.loader` (`ScriptMetadataLoader`, `ScriptPaths`: script files and their descriptions), `script.env`
(`PythonEnvironment`, `ScriptDependencies`, `RequirementsGenerator`, `DependencyImportException`: the bundled Python
and the packages installed into it), `script.source` (`ScriptContext`, `ScriptSource`, `DataSource`, `RawSource`,
`TemporaryCopyService`: what a script reads and writes; data access goes through `api.GeoHammerApi`, decision 16) and `script.execution` (`ScriptExecutor`, `ExternalScriptExecutor`,
`EmbeddedScriptExecutor`, `JepInterpreter`, `LineOutputStream`: running a script). Dependencies go one way: `script` →
`env`, `execution`, `loader`, `model`; `execution` → `env`, `source`, `loader`, `model`; `env` → `loader`;
`loader` → `model`. `model` and `source` import no other script package. Clients (`ScriptExecutionTool`, MCP tools)
know only the runner, `script.loader` and `script.model`.
`ScriptExecutor` is the only abstraction, a base class, since there are two ways to run a script (decision 12).

*Why:* the former flat package mixed preparation, dependencies and execution, and the model sat in the same package
as the runner that uses everything, so the dependencies formed a cycle. *Alternative:* enforce the direction with
ArchUnit — rejected to avoid a new dependency; the direction is kept by review.

### 8. Processes run through `util.CommandExecutor` with a `Command`

`CommandExecutor` moves to `util`, next to `OperatingSystemUtils`, which already starts processes; it knows nothing
about Python and also serves `AgentController`. It takes a record `Command(args, variables)`:
`execute(command, output)`. `Command.withVariable(name, value)` returns a copy with one more variable. The three
overloads with optional environment are replaced by this one method.

*Why:* with `createCommand` and a separate `getVariables` every caller had to pass both, and forgetting the variables
ran Python without isolation. Only `PythonEnvironment` creates Python commands, and its commands carry the variables.

### 9. Names state the role

- `BundledPython` → `PythonEnvironment`: interpreter, its packages and how to start it; `prepare` unpacks it,
  `createCommand` describes a start, `getConstraintsFile`, `getHome`, `getJepLibrary`, `getUserSitePackages` give its
  paths. It starts no process itself.
- `PythonRuntime` → `JepInterpreter`: the interpreter inside the JVM on its own thread.
- `ScriptFileCopy` → `TemporaryCopyService` with `create`, `loadBack(file)`, `delete`: a service for temporary copies
  of open files, not one copy.
- `ScriptRequirements` → `RequirementsGenerator`.
- `CommandLineScriptExecutor` → `ExternalScriptExecutor`; `EmbeddedScriptExecutor` keeps its name.
- `ScriptMetadata.replacesInput()` → `isReplacingFile()`.
- One word per level: a *run* is the script on the user's files (`ScriptRunner`, `ScriptExecutionException`); *submit* starts work and
  returns a future (`ScriptRunner.submit`); *execute* processes one file synchronously
  (`ScriptExecutor.execute`, `executeOnFile`, `JepInterpreter.execute`).
- `JepInterpreter.execute(script, context, output)` runs a script and returns when it ends (decision 15).

*Why:* "bundled" said where the Python comes from, not what the object is, and "runtime" already named the unpacked
folder and the former run mode, so `BundledPython` and `PythonRuntime` could not be told apart.

### 10. The description declares only `embedded`; the source type follows from the file

`ScriptMetadata` gets `@JsonProperty("embedded") boolean embedded`; `runtime`, `raw_input` and the enum
`ScriptRuntime` are removed. `ScriptSourceType { DATA, RAW }` with `of(file, metadata)` is the only place that decides
the input: `DATA` (rows named by `DataSource`, read and written through `GeoHammerApi`) for an embedded script on a `CsvFile` or `NmeaFile`, `RAW` (a temporary
copy, `RawSource` or a path argument) otherwise. The runner calls it for the snapshot, `EmbeddedScriptExecutor` for
the source.

*Why:* the input kind was decided twice (`runtime == EMBEDDED && !rawInput` in the runner, `rawInput` in the
executor), and a mismatch would break Undo. All built-in scripts that read GPR or sonar files parse the binary format
themselves, so the file type already tells which input they need. *Trade-off:* embedded scripts lose row access on
GPR and sonar files (planned in `embedded-script-sources`). No release had the old fields, so there is no compatibility
code; the three built-in descriptions are updated.

### 11. `ScriptDependencies.install` owns the dependency policy

`install(script, output)` absorbs `PackageInstaller` and `ScriptImports`: generate the requirements file if missing →
check imports → `pip install --user -c <constraints>` → check again → when a module still does not import,
`--force-reinstall` once → check again, else `DependencyImportException` naming the module and the requirements file.
It holds one lock for the whole environment, so two runs never install packages at the same time. The confirmation
dialog and `confirmReinstallDependencies` are removed.

*Why:* the dialog protected the system Python; the bundled user folder belongs to GeoHammer, so repairing it needs no
question. Concurrent pip runs into one folder leave half-installed packages, the case the reinstall exists for.
*Trade-off:* a reinstall does not help when the requirements file itself is wrong; the error names the file to fix.

### 12. Runner API without a listener

`submit(files, metadata, params)` locks the files and returns `CompletableFuture<String>` with the output of the
run. MCP shows the output only when the run ends; its progress shows the elapsed time, without the last line of the
output that `master` showed. Callers validate the parameters before it (`ScriptMetadata.validateParameters`: the panel shows the error, MCP
returns it). When a file is busy, the future fails at once with `ScriptExecutionException`, without a task. The first
error stops the run: the runner fails the future with `ScriptExecutionException`, which holds the error
text and the output up to it; a cancel fails it with `CancellationException`, without output. `TaskService` logs
the failure once as a warning.
The panel shows the error and the output in a dialog, or the success message; MCP turns them into its own text.
*Why:* the error text is built where the script runs and its cause and output are known; the runner stays free of UI,
so an agent's run opens no dialog and the error path is unit tested. Since the run stops at the first error, the
dialog at the end of the run comes at the moment of the error.
*Trade-off:* a run on several files stops at the first failed file; the files already processed keep their changes in
the undo step of the run.
`ScriptRunner.submit` reads as the chain of a run: prepare Python and the dependencies, choose the executor, run the
script on every file, record one undo step, return the output of the files. It runs on the shared executor through
`Tasks.submitCompletable`, whose future interrupts the run when it is cancelled, also before the run started; the
future is registered in `TaskService` with its default cancel. `ScriptExecutor` is an abstract class with a template
`execute`: the executors implement the protected `execute` that takes `onOutput`, like `CommandExecutor` and
`JepInterpreter`, and only run the script and pass its lines; the public `execute` shows each line in the status bar under the
script name as it comes, returns the whole output, and turns any failure into `ScriptExecutionException` with the
error text (the exit code of a process, the Python error of Jep) and the output up to it. The runner joins the output
of the files; it does not touch the output or the status bar. The output is not limited, as it fits in memory; each
client limits what it shows: the panel dialog the last 15 lines, as on `master`, MCP the last 20000 characters. A
changed file keeps its snapshot for undo even when the script failed on it. A cancel ends the run at once: the files
are released when the future completes, and callers cancel through the future they got. The release may come after a
caller is notified, so the panel takes the files of its own finished run as free.
The process tree is stopped; an embedded script runs to its end (decision 15), and the undo step with its changes is
pushed then. `getRunningScript(file)`
returns the running `ScriptMetadata` or null and replaces `isExecuting` and `getExecutingScriptMetadata`.
`ScriptRunListener` and the latch in `RunScript` are removed; no new event is added.

*Why:* every client used the listener only to learn the end of its own run, which the future gives. *Trade-off:* when
an agent's run finishes on the file shown in the panel, the panel shows the end only when the file is selected again;
this is the current behavior as well.

### 13. Work per run and per file

Per run: `ScriptDependencies.prepare` checks the operating systems of the script, prepares Python (failing when the
bundled Python is missing) and installs dependencies; the runner picks the executor by the `embedded` flag
(`EmbeddedScriptExecutor` or `ExternalScriptExecutor`), and at the end pushes one undo frame. Per file: snapshot, `execute`, and reload a file the script
changed; the snapshot of a changed file is kept for undo even when the script failed. Executors run the script and send
the analytics event; the reload moves from them to the runner.

*Why:* dependencies were checked per file although the script is the same for all files. Analytics stays per file so
the metrics do not change.

### 14. No reinstall question and no run event

The `confirmReinstall` callback planned for `submit` and a `ScriptRunFinishedEvent` are not added (decisions 11 and 12).

### 15. An embedded script is not stopped; its output goes line by line

`JepInterpreter` runs scripts one at a time on its `jep` thread and keeps no execution state. `execute` waits for
the script to end even when the calling thread is interrupted, then throws the failure of the script, if any, or
`InterruptedException`; the interrupt status is kept in both cases, so a cancelled run stops before the next file. stdout and stderr of the
embedded Python go to one `LineOutputStream` for the JVM (`JepConfig.redirectStdout`); the interpreter connects it to
`onOutput` of the script for its run, and the stream passes every line as it ends. `execute` takes `onOutput` like
`CommandExecutor` does for processes; a stream passed in would still need the JVM-wide stream switched to it and would
move the line splitting to the caller. The user site is only put on `sys.path` (`JepConfig.addIncludePaths`); its
`.pth` files are not read, as no script dependency has one.

*Why:* stopping a running Python thread needed `PyThreadState_SetAsyncExc` from a second interpreter and an execution
state shared between three threads; the prototype does without. This replaces the interrupt of `embedded-script-sources`,
which stopped Python loops in about 40 ms but let a long native call finish first. *Trade-off:* a cancelled embedded script keeps running and
may change its file after the run ended; text its threads print after it ended is dropped.

### 16. Embedded scripts work with data through `GeoHammerApi`

`GeoHammerApi` (package `api`) is a Spring component that reads and writes the data of an open file without
exposing domain objects: series with header, unit and semantic; series values, line indexes, marks and row times of a
row range; adding a series, writing series values, replacing marks, removing rows, and saving chosen rows of a CSV file
to another file. A file is named by its absolute path among the open files (`FileManager`); the row range is an `IndexRange` (`rowRange`), and row and mark indices are relative to its start and
strictly increasing. Arrays are Jep `NDArray`s: the script gets numpy arrays (NaN for an empty value) and passes any
one-dimensional numpy array, which the API converts to the type it needs. `ScriptContext` carries the component as
`api()`; `DataSource` is `record DataSource(String path, IndexRange rowRange)`, which tells the script what it runs
on. Every argument is checked before the file changes. The API takes no lock and records no undo: the runner holds the
file and the snapshot, as before. Removing rows runs on the FX thread, where charts read the rows, and reloads the file;
the row range is stale after it, so a script removes rows last. The removal loop repeats the one of
`TraceTransform.removeLine` (marks, selection, lines) instead of sharing it, to keep the change local.

*Why:* scripts work with numpy, and with `NDArray` neither direction leaks Java types into a script (`double[]` takes
only float64, `int[]` only int32); the API covers what the built-in CSV scripts do with data (row times for splitting
by time gaps, row removal for cleaning and decimation, saving marked rows as a targets file).
*Trade-off:* the API depends on Jep, so MCP tools cannot call its array methods as they are; sharing it with MCP needs
methods on primitive arrays later. A Python list is not accepted where an array is expected.

### 17. The macOS archive is signed when it is built

Notarization checks every Mach-O file inside nested archives, and macOS checks each binary's own signature when it is
loaded, so a signed zip would not help: `build-python-archive.sh` signs every binary with the Developer ID before
packing when `CODESIGN_IDENTITY` is set, the interpreter with hardened runtime and the entitlements of the app (library
validation is off: packages installed later are signed by other teams). `python-archives.yml` sets it only in the Pro
repository, which has the signing secrets; the public build stays ad-hoc signed. The signed archive from Pro is the
one committed to `assembly/python/`.

### 18. Licenses of the bundled Python are shipped with the app

The `install_only` builds of python-build-standalone carry only the CPython license, so `NOTICE.txt` lists the
components of the runtime and `THIRD-PARTY-LICENSES.txt` holds their texts, taken once from the `licenses/` folder of
the full build of the same release; both are updated when `PBS_RELEASE` or the bundled packages change. `_dbm` is
removed from the archives: on Linux it embeds Berkeley DB, whose license requires shipping the source code of the
whole program, and no script needs it.

### 19. The archives are committed to `assembly/python/`, where the app looks for them

The archives lie in `assembly/python/` in the repository, and the installers put them under the same path next to the
app, so one relative path finds them in a run from the source tree (IDE, `javafx:run`, tests: the working folder) and
in the installed app (next to the jar), without a Maven step and also after `mvn clean`. The archives are a part of
the runtime the user does not work with, so they stay with the other build inputs in `assembly/` rather than next to
`templates/` and `scripts/`; the user folder keeps its own name, `~/.geohammer/python`. Alternatives rejected: keep
them in `assembly/<os>/` and copy them to `target/python/` during `process-resources` — an IDE build does not run that
copy, so a script run from the IDE failed after a clean build; a second, development-only lookup path in the code.
Git LFS is not used: a clone without it gets pointer files instead of the archives, and the archives change only with
a new Python or Jep.

### 20. Archive contents

One ZIP per platform with the Python home at its root: CPython 3.14.11 from python-build-standalone
`install_only_stripped` (no debug symbols, no `.pdb` files), pip, Jep 4.4.0 and `constraints.txt` with
`numpy>=2.5,<3`. The build script removes numpy, setuptools, wheel and `_distutils_hack`; Tcl/Tk, `tkinter` and
`_tkinter`; `idlelib`, `turtledemo`, `lib2to3`, `pydoc_data`, `ensurepip`; `_dbm` (decision 18); `__pycache__`
folders; the console-script wrappers in `bin/` or `Scripts/`, which carry the build machine's path; and every symbolic
link.

*Why `>=2.5,<3`:* Jep is built against numpy 2.5 headers, and numpy 2.x extensions built against one version run with
later 2.x versions. *Why ZIP:* the JDK reads ZIP but not `tar.gz`, so no new dependency is needed. ZIP keeps neither
symbolic links nor Unix permissions, so `PythonEnvironment.getPath()` uses `bin/python3.14` instead of the
`bin/python3` link and unpacking sets the executable bit on `bin/`. *Alternative:* `tar.gz` with Apache Commons
Compress — rejected: a dependency to save about 4 MB per archive.

### 21. Build script on three platforms

`assembly/build-python-archive.sh` runs on all three platforms, in Git Bash on Windows, and maps `uname` to the
python-build-standalone triple:

| Platform | Triple | Jep build |
|---|---|---|
| macos-aarch64 | `aarch64-apple-darwin` | clang, then `install_name_tool -add_rpath @loader_path/../../..`; signed (decision 17) |
| linux-x86_64 | `x86_64-unknown-linux-gnu` | gcc with `LDFLAGS=-Wl,-rpath,$ORIGIN/../../..`, so `libjep.so` finds `lib/libpython3.14.so` |
| windows-x86_64 | `x86_64-pc-windows-msvc` | MSVC, found by setuptools on the runner |

After the Jep build it removes the parts of decision 20, writes `constraints.txt` and packs the home into
`assembly/dist/<platform>.zip` (ignored by git) with Python's own `zipfile`.

### 22. Workflow

`.github/workflows/python-archives.yml` runs on `workflow_dispatch` and on a `push` that changes the build script or
the workflow; GitHub offers manual runs only for workflows on the default branch, so the push trigger builds from a
branch. It runs in both repositories; only the macOS signing step is gated to Pro. Matrix: `macos-latest`,
`ubuntu-22.04` (glibc 2.35, below every Linux user in the analytics), `windows-latest`. Steps: Liberica JDK 21 (with
`include/jni.h`), the build script, upload of `assembly/dist/<platform>.zip`. The developer downloads the archives of
the Pro run and commits them to `assembly/python/`. *Alternatives:* building in every release — rejected, archives are
built once and kept in the repository; a manylinux container — rejected, no Linux user runs a system older than glibc
2.35.

### 23. Testing the archives with the project tests

There is no separate smoke test, and the archives workflow runs no tests. Once committed next to the code, the regular
CI (`mvn package` on the three platforms) runs the project's Python tests against them: `PythonEnvironment.prepare`
unpacks the archive into a user folder away from the build folder, so a path baked in at build time fails, and
`JepInterpreter` starts Jep and passes arrays. numpy is not in the archive, so the Python tests install it into the
user base through `ScriptDependencies` with the archive's constraints, as the application does; this needs network
once per machine. The scenario "Column read without numpy" is checked by hand: Jep shares `sys.modules` between its
interpreters, so once a test has loaded numpy it stays importable.

### 24. Unpacking into the user folder

`PythonEnvironment` unpacks the archive into `~/.geohammer/python/<platform>/runtime/`; the user base, where packages
go, stays `~/.geohammer/python/<platform>/`, so a new runtime leaves the packages untouched. `prepare` computes the
SHA-256 of the archive and returns when `runtime/` holds the same checksum; otherwise it deletes `runtime/`, unpacks
into it (rejecting entries that leave the folder), sets the executable bit on `bin/` and writes the checksum last, so
an unpacking that did not finish is repeated on the next run. The result is remembered for the session, and a lock
covers two runs that check at once; a second GeoHammer instance is not a concern, the application runs as a single
instance. `prepare` runs on the background thread of the run, never on the FX thread. *Why a checksum:* the user
folder survives updates, and a changed archive (a new Python or Jep, whose Java part is in the jar) has to replace the
runtime without a version number kept by hand. *Alternative:* unpack into a temporary folder and move it into place —
dropped: the checksum written last already marks an unfinished unpacking. *Alternative:* run Python from the
application folder, unpacked at build time — rejected in favour of the user folder.

### 25. Embedded script API: sources, typed parameters, direct writes

`script_context` gives `sources()`, a list of one source, `params()` and `api()` (decision 16). `ScriptSource` is a
marker interface for `DataSource` and `RawSource`; nothing in Java switches over the kinds, so it is not sealed.
`ScriptContext`, `DataSource` and `RawSource` are records, so Python reads them through accessors (`sources()`,
`path()`). The list exists so the API does not break when several sources arrive; "Apply to all" still runs the
script once per file.

Parameters arrive typed: `ParameterType.parse` turns INTEGER and LINE_INDEX into `Integer`, DOUBLE into `Double`,
BOOLEAN into `Boolean` and every other type into `String`; empty values are left out and undeclared names keep their
string. Jep converts them to Python `int`, `float`, `bool` and `str`, and `Map.get` returns `None` for a missing name.
*Alternative:* typed getters — rejected, in Python the value's own type is enough.

Writes go straight to the file, without staging: a script that fails or is cancelled leaves what it wrote, and one Undo
removes it (decision 6). There is no check that the file changed during the run: editing a file while a script runs on
it is rare. Columns written to NMEA files land in the meta rows in memory and are dropped on save, like filter columns.
*Alternatives:* a source per file type — rejected, no file type needs its own data calls; keeping data calls on
`script_context` — rejected, every script would break again when several sources arrive.

### 26. The temporary copy is shared by both executors

`TemporaryCopyService` creates the temporary copy of a file (`save(temp, range)` with a line range, a disk copy for a
`TraceFile` without one, `save(temp)` otherwise), loads it back into the open file and deletes it. Both executors use
it, so an embedded script on a GPR or sonar file gets exactly the copy a command-line script gets, and its result is
loaded back under the same rule. *Alternative:* a copy prepared for embedded scripts only (current meta for GPR) —
rejected: the behaviour must match command-line scripts.

### 27. Jep 4.4.0 embeds the real CPython 3.14

Jep embeds CPython through JNI, so numpy and scipy work unchanged and Java objects are callable from Python. Jep 4.4.0
is published on Maven Central as `org.ninia:jep` (from 4.3.0 the old `black.ninia:jep` is only a relocation pom); the
jar and `libjep` must be the same version. CPython 3.14 is the version most users ran scripts with in the six months
before the change (usage analytics), and Jep 4.4.0 supports it. *Alternatives:* GraalPy — native extensions are supported only partly; Jython — no numpy.

### 28. Packages are installed with `pip --user` into `PYTHONUSERBASE`

Every Python command runs with `PYTHONUSERBASE=~/.geohammer/python/<os>-<arch>` and installs with
`pip install --user`, so Python installs into and imports from the user site, and `pip show`, `--force-reinstall` and
the import check work unchanged. The minor Python version is part of the path, so packages of different Python
versions never mix; the platform folder keeps architectures apart. No command may run Python with `-s`, `-I` or
`PYTHONNOUSERSITE`: they disable the user site. The application folder is never written: on macOS it is inside the
signed `GeoHammer.app`, on Linux it is owned by root, and an update replaces it. *Alternatives:* a venv in the user
folder — `pyvenv.cfg` stores the absolute path of the interpreter, so moving or updating the application breaks it;
`pip install --target` — `pip show` does not see target folders.

### 29. UXO Anomaly Marker on the data API

The anomaly search keeps its lines and works on numpy arrays of the rows instead of a DataFrame. pandas stays for the
running median: `rolling(W, center=True, min_periods=1).median()` shortens the window at the file ends and skips NaN,
which `scipy.ndimage.median_filter` handles differently. Coordinates are read by the values of the
`latitude-column`/`longitude-column` parameters, resolved from the semantic and overridable by the user, as the
process version did. `Auto-Marked` is kept for compatibility, toggled for every row whose marked state changed. The
equality with the process version was checked once during implementation, not kept as a test: the old script is
gone.

### 30. Auto Time Lag Correction on the data API

Lines come from the line structure of the file instead of a hidden `line-column` parameter. Columns are read by their
exact names. `<series>_LAG` is written as numbers with the unit of the series, like the Time Lag filter; saving prints
the shortest decimal form, so values read from the file are written back as they were. Each
`print("Error: …"); sys.exit(1)` became `raise RuntimeError("…")`, so the run fails with the message. The script needs
only numpy. A Java test runs it on a generated serpentine survey with a known lag; the equality with the process
version was checked once on the demo file and a real QuSpin survey.

### Threads, events, data

Preparation and installs stay on the background script task; their messages and the pip output go to the status bar
(`Status`), the script output too, and the script output also comes back in the result; installs wait
for the environment lock (decision 11). No FX-thread work is added except the file reload, which the runner does
instead of the executors. No events, file data or `setUnsaved` behavior change; undo changes only in when the snapshot
of a copy loaded back is taken (decision 6).

## Risks / Trade-offs

- **User scripts tied to the system Python** (system-only packages, numpy 1.x, packages without CPython 3.14 wheels)
  stop running → BREAKING note in the proposal; the pip error is shown in the script output.
- **First run needs network** for every command-line script whose packages were in the system Python → shown as the
  installer output; same as embedded scripts today.
- **Built-in command-line scripts not yet run on numpy 2.5 / pandas 3** → task to run each of the 10 on demo data
  before archiving; fixes to script code, if any, are made in this change.
- **Embedded scripts lose rows on GPR and sonar files** (decision 10) → no built-in script used them; a user script
  that needs it reads the temporary copy instead.
- **Direction of package dependencies is not checked by a test** (decision 7) → kept by code review.
- **Reinstall cannot fix a wrong requirements file** (decision 11) → the error names the module and the file.
- **The panel misses the end of an agent's run on the shown file** (decision 12) → unchanged from today.
- **Larger first-run cost**: a user who never ran an embedded script now unpacks the runtime (40–75 MB) on the first
  command-line run → one-time, shown in the output.
- **The notary service rejects code inside the archive** → the macOS binaries are signed with the Developer ID
  (decision 17); the first Pro release after this change shows the notary log.
- **A first run without network** unpacks the Python but cannot install numpy → the run fails with the installer
  output, as for any missing package.
- **Disk use** → 40–75 MB unpacked in the user folder plus a 14–26 MB archive in the application. Uninstalling
  GeoHammer leaves the unpacked Python, as it leaves installed packages.
- **Repository size** → about 60 MB of archives per rebuild in git history; rebuilds come only with a new Python or Jep
  (decision 19).
- **Linux older than glibc 2.35** → loading Jep fails there. No current user is affected; a manylinux build can be
  added to the workflow later.
- **A long embedded computation cannot be cancelled** (decision 15) → the run ends at once and the script finishes in
  the background; a computation that must be stoppable runs as a command-line script.

## Migration Plan

- **Users** get one release with all of it; embedded scripts were never released. User command-line scripts install
  their packages once more into the user folder on their next run.
- **Developers** delete the local `python/` folder of the prototype; the application and tests use the committed
  archives. Packages installed in `~/.geohammer/python/<platform>/` during development stay where they are.
- Rollback is a code revert; the user folder needs no cleanup.

## Open Questions

- **Windows: `python314.dll`.** Windows looks for a DLL's dependencies next to `java.exe`, in system folders and in
  `PATH`, not next to `jep.dll`, so `jep.dll` may not find `python314.dll` in the home. The Windows CI run of the
  Python tests answers it; if they fail this way, `JepInterpreter` calls `System.load(home/python314.dll)` before
  `MainInterpreter.setJepLibraryPath`.
