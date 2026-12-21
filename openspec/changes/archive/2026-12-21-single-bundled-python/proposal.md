# Proposal

## Why

Python scripts ran only as a separate process on a temporary copy of the file: GeoHammer wrote the file, the script
parsed it again (CSV separators and headers, binary formats) and GeoHammer read the result back, and hidden column
parameters existed only to tell the script column names GeoHammer already knew. Running a script inside GeoHammer on
the data it has already read removes that round trip. Such embedded scripts need a CPython with Jep, and Jep has no
binary builds: `pip install jep` needs a C compiler and a JDK, so it cannot be installed on user machines and has to
ship prebuilt. Command-line scripts ran on
the system Python, so users had to install Python themselves, point GeoHammer at it and keep two package sets with two
numpy versions; a missing or too old system Python was the most common reason a script did not run. With one shipped
Python for all scripts, every script works on a clean machine, and two Python selection paths disappear from the code.
Related issue: #1079.

## What Changes

- **Embedded scripts.** A script with `"embedded": true` runs inside GeoHammer in Jep 4.4.0 (new dependency
  `org.ninia:jep`) on the data of the open file instead of a file copy; scripts without the flag run as a process as
  before.
- **Built-in scripts move to embedded runs.** UXO Anomaly Marker and Auto Time Lag Correction read and write the open
  file through `script_context`, with unchanged algorithms. UXO Anomaly Marker now processes files whose header is not
  on the first line; Auto Time Lag Correction drops its hidden `line-column` parameter, writes `<series>_LAG` with the
  unit of the series, fails the run with the reason when no estimate is found, and needs only numpy.
- **One shipped Python.** Three prebuilt archives are committed to `assembly/python/`, one each for
  `windows-x86_64`, `linux-x86_64` and `macos-aarch64`. Each holds CPython 3.14 from python-build-standalone, pip, Jep
  built against that CPython and a numpy constraint for script packages. numpy (needed only to build Jep), Tcl/Tk,
  `tkinter`, `idlelib`, `turtledemo`, `lib2to3`, `pydoc_data`, `ensurepip`, setuptools, wheel and `_dbm` are left
  out.
- **Build of the archives.** `assembly/build-python-archive.sh` builds and slims an archive on each platform; the
  `python-archives` workflow runs it on the three platforms. In the Pro repository it signs every macOS binary with the
  Developer ID for notarization. Every installer packs the archive of its platform under the same path,
  `assembly/python/`.
- **First script run.** Before the first run of any script GeoHammer unpacks the archive into the user folder
  `~/.geohammer/python/<os>-<arch>/`. A changed archive replaces the unpacked Python and keeps the packages.
- **Every script runs on it.** Command-line scripts start the unpacked interpreter as a process, with the same
  temporary file copy and arguments as before; a system Python is no longer looked up, version-checked or used.
  Commands of the bundled Python do not see `PYTHONHOME` or `PYTHONPATH` of the user environment; command-line scripts
  still import the shipped helper modules from the scripts folders.
- **One package folder.** Packages of all scripts install into the user folder with numpy limited to `>=2.5,<3`, the
  range Jep is built for. A package installed for one script is available to every script. Dependencies are installed
  once per run and one run at a time; a module that does not import after installing is repaired by one automatic
  reinstall instead of a confirmation dialog.
- **Embedded scripts on every file type.** The kind of input follows from the file type. On CSV and NMEA files an embedded script reads and writes rows, columns,
  lines and marks through `script_context.api()` (`GeoHammerApi`), can remove rows and save chosen rows of CSV files.
  On GPR and sonar files it gets the path of a temporary copy of the file, loaded back as for command-line scripts.
  Parameters arrive with their declared types. Writes go to the file as the script runs, and one Undo restores all
  files of a run, also after a failure or a cancel.
- **Runs.** A run on several files stops at the first failed file. A run does not start while another script runs on
  one of its files. Cancelling a run ends it at once and frees its files; a running embedded script is not stopped and
  runs to its end.
- **Licenses.** `NOTICE.txt` lists the components of the shipped Python and `THIRD-PARTY-LICENSES.txt` holds their
  license texts; both ship with every installer.
- **Removed:**
  - the "Python executable" field in Settings → Paths and its saved value; **BREAKING** for users who chose a Python
    there: the choice is ignored;
  - the MCP tool `set_python_path`; **BREAKING** for agents that call it;
  - the Python version check and its "install Python" message;
  - the confirmation dialog for reinstalling dependencies.
- **BREAKING for user scripts:**
  - packages are installed once more into the user folder on the next run of each script, which needs network;
  - a requirement on numpy 1.x or another numpy outside `>=2.5,<3` fails to install;
  - a package without a binary build for CPython 3.14 fails to install unless the machine can build it.
- **Script code follows a target structure** (design, decisions 7–14): script packages with one-way
  dependencies, one `ScriptExecutor` base class, short call chains and names that state each class's role.

## Capabilities

### New Capabilities

- `uxo-anomaly-marker`: what the UXO Anomaly Marker script finds and what it writes to the processed file.

### Modified Capabilities

- `auto-time-lag`: the script runs on the open file data, writes the lag column with the unit of the series, and
  reports failures as errors of the run.
- `script-execution`:
  - scripts run either as a process or embedded in GeoHammer, declared by `embedded` in the description;
  - every script runs on the shipped Python, unpacked into the user folder on the first run, and shares its package
    folder and numpy range;
  - the Python used for scripts is no longer configured in the settings or through MCP;
  - the kind of input of an embedded script follows from the file type;
  - embedded scripts run on every file type, get typed parameters, remove and save rows, and are undone in one step;
  - dependencies are installed once per run, one run at a time, and repaired by one automatic reinstall;
  - a failed file stops the run, a busy file blocks a run, and cancelling does not stop a running embedded script.

## Non-goals

- Changing how command-line scripts receive data or return results (temporary copy, arguments, loading back).
- Migrating the command-line scripts to embedded runs.
- GPR samples in the data API; several sources in one run.
- Making the archives smaller; macOS x86_64 and Linux or Windows on arm64.
- Keeping the system Python as a fallback or an option.
- Installing packages without network.

## Impact

- **Repository:** `assembly/python/<os>-<arch>.zip` (13 MB Windows, 20 MB macOS, 28 MB Linux),
  `assembly/build-python-archive.sh`, the `python-archives` workflow, `THIRD-PARTY-LICENSES.txt`. Build files stay
  identical in the public and Pro repositories.
- **Dependencies:** `org.ninia:jep:4.4.0`.
- **Packaging:** `pom.xml` and `assembly/linux/zip.xml` pack the archive and the license files.
- **Code** (target structure in design, decisions 7–14):
  - packages `script` (`ScriptRunner`), `script.model`, `script.loader`, `script.env` (`PythonEnvironment`,
    `ScriptDependencies`), `script.source`, `script.execution` (`ScriptExecutor`, `EmbeddedScriptExecutor`,
    `ExternalScriptExecutor`, `JepInterpreter`); `api` (`GeoHammerApi`); `CommandExecutor` and `Command` move to
    `util`;
  - `ScriptRunner.submit` returns `CompletableFuture<String>` (output, or `ScriptExecutionException`) and runs on the
    shared executor; the file reload and the undo frame move from the executors to the runner;
  - removed: `ScriptCoordinator`, `ScriptRunListener`, `ScriptRuntime`, `PythonInterpreter`, `PythonVersion`,
    `PythonExecutable`, `PackageInstaller`, `ScriptImports`, the Python path in `PathSettings` and `PathsTab`,
    `SetPythonPath`;
  - clients: `ScriptExecutionTool`, MCP `RunScript` and the script tools.
- **Scripts:** `auto_time_lag_correction` and `uxo_anomaly_marker` run embedded on the data API, with tests that run
  them on generated data; the requirements of
  the command-line scripts resolve to binary builds for CPython 3.14 with numpy 2.5 and pandas 3.
- **Size:** installers grow by one archive, 14–26 MB; the unpacked Python takes 40–75 MB in the user folder.
