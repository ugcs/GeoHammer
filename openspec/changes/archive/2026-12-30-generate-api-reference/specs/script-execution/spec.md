## ADDED Requirements

### Requirement: Scripts run in the background at the same time

Every run of a script SHALL run in the background, and the map, the charts and the other tools SHALL stay usable
while it runs. Runs SHALL NOT wait for each other: two scripts, embedded ones included, SHALL run at the same time,
and an embedded script SHALL be able to run a stored script through the app API and get its result. A run on several
files SHALL process them one after another. While a script started from the script panel runs on the selected file,
the panel SHALL be disabled.

#### Scenario: Two files at once
- **WHEN** the user runs an embedded script with "Apply to all" on two CSV files
- **THEN** the script runs on the first file and then on the second

#### Scenario: Two scripts at the same time
- **WHEN** an embedded script runs on one file and the user runs another embedded script on another file
- **THEN** the second script starts at once and both run

#### Scenario: Script runs a script
- **WHEN** an embedded script runs a stored embedded script on its file through the app API
- **THEN** the stored script runs and the calling script gets its result and goes on

### Requirement: Process script results are loaded back into the open file

A process script SHALL work on a temporary copy of the file in its own format. After the script ends without error
the copy SHALL be loaded back into the open file as one undo frame: one Undo restores the file, the traces of a GPR
file included. When the script fails or is cancelled, the open file SHALL stay unchanged. The temporary copy SHALL be
deleted in every case.

#### Scenario: Script rewrites the copy
- **WHEN** a process script removes every second trace of the SEG-Y copy
- **THEN** the open file shows half of the traces, is marked as unsaved, and Undo restores all traces

#### Scenario: Script fails
- **WHEN** a process script changes the copy and then exits with an error
- **THEN** the open file is unchanged and the copy is deleted

### Requirement: Embedded script changes are undone call by call

What an embedded script changes SHALL go to the file as the script runs: after each changing call of the app API the
file SHALL be marked as unsaved and the charts and the map SHALL show the new data. Each such call SHALL be its own
undo frame, also when the run then fails or is cancelled. Calls the script groups into one task with `withUndo` SHALL
be one undo frame. A change that adds no undo frame through the app API, such as a change of marks, SHALL add none in
a script.

#### Scenario: Undo after a run
- **WHEN** an embedded script adds two columns to a CSV file, each with one call, and the user presses Undo twice
- **THEN** both columns are gone and the file data equals the data before the run

#### Scenario: Grouped changes
- **WHEN** an embedded script adds two columns to a CSV file in one `withUndo` task and the user presses Undo once
- **THEN** both columns are gone

#### Scenario: Error after a write
- **WHEN** an embedded script writes a column and then raises an exception
- **THEN** the file has the column, and one Undo removes it

## MODIFIED Requirements

### Requirement: Script inputs are declared in the script description

A process script SHALL receive, besides the path of the temporary copy of the processed file, only the parameters
declared in its JSON description. An embedded script SHALL receive no command line arguments; it SHALL receive
through the global object `script_context` the app API, the declared parameters and, as the parameter `source-path`,
the absolute path of the open file it is run on. GeoHammer SHALL NOT pass column names or other values to scripts
through environment variables.

#### Scenario: Script without declared parameters
- **WHEN** a process script declares no parameters and runs on a file
- **THEN** the script receives only the path of the copy of that file

#### Scenario: No column environment variables
- **WHEN** a script runs on a CSV file whose template defines a latitude column
- **THEN** the script environment contains no variable carrying that column name

#### Scenario: Embedded script parameters
- **WHEN** an embedded script declares an INTEGER parameter `window` and the user runs it with `101`
- **THEN** `script_context.params()` gives `101` for `window` and the script receives no command line arguments

#### Scenario: Path of the open file
- **WHEN** an embedded script runs on the open file `/data/survey.csv`
- **THEN** `script_context.params()` gives `/data/survey.csv` for `source-path`

### Requirement: Scripts use the bundled Python

Every script SHALL run with the CPython shipped with GeoHammer for Windows x86_64, Linux x86_64 and macOS arm64 as an
archive inside the application, and SHALL NOT use a system Python. Before the first run of any script the archive
SHALL be unpacked into `~/.geohammer/python/<os>-<arch>/`, and unpacked again only when it changed or the previous
unpacking did not finish. A missing archive SHALL fail the run with an error naming it, before the script starts.

#### Scenario: No system Python
- **WHEN** no Python is installed on the machine and the user runs the data decimation script on a CSV file
- **THEN** the script runs and the file gets the decimated rows

#### Scenario: Older system Python
- **WHEN** only Python 3.7 is installed on the machine and the user runs a command-line script
- **THEN** the script runs with the bundled Python and no message asks to install Python

#### Scenario: First script run
- **WHEN** the user runs a script for the first time after installing GeoHammer
- **THEN** the Python is unpacked into `~/.geohammer/python/<os>-<arch>/` and the script runs

#### Scenario: Later run
- **WHEN** the Python is already unpacked from the shipped archive and the user runs a script
- **THEN** nothing is unpacked and the script runs

#### Scenario: Unpacking interrupted
- **WHEN** GeoHammer was closed while unpacking the Python and the user runs a script after restarting
- **THEN** the Python is unpacked again and the script runs

#### Scenario: Bundled Python missing
- **WHEN** the archive for macOS arm64 is missing in the application and the user runs a script on macOS arm64
- **THEN** the run fails with an error naming that archive and the file is unchanged

#### Scenario: Every release platform
- **WHEN** the user runs the UXO anomaly marker and the data decimation script in a release build on Windows x86_64,
  Linux x86_64 or macOS arm64
- **THEN** both scripts run

### Requirement: Scripts use a supported numpy

Scripts SHALL get numpy from their requirements, installed into the user folder like other packages, within the
range the shipped Python supports, `>=2.5,<3`. When the requirements of a script need a numpy outside this range,
installing them SHALL fail with the installer output naming the conflict, and the script SHALL NOT run.

#### Scenario: Script requires another numpy version
- **WHEN** the requirements file of a script asks for numpy 1.26 and the user runs the script
- **THEN** the run fails, the output names the numpy conflict, nothing is installed and the file is unchanged

#### Scenario: numpy installed from the requirements
- **WHEN** the user runs for the first time a script whose requirements list numpy
- **THEN** a numpy version within `>=2.5,<3` is installed into the user folder and the script runs

#### Scenario: Dependency built on numpy
- **WHEN** the UXO anomaly marker installs scipy and numpy is not installed yet
- **THEN** scipy and a numpy version within `>=2.5,<3` are installed into the user folder and the script runs

#### Scenario: Column read without numpy
- **WHEN** numpy is not installed and an embedded script without numpy in its requirements reads a column
- **THEN** the script gets the values of the column and numpy is not installed

### Requirement: Embedded scripts get the selected line

When an embedded script has a line parameter, it SHALL get the index of the selected line and SHALL be able to read
the range of rows of that line. The script itself limits its work to that range. Reading a line the file does not
have SHALL be rejected with an error that lists the line indices of the file.

#### Scenario: Script on one line
- **WHEN** an embedded script with a line parameter runs on line 2 of a file with three lines, and reads and
  writes a column in the range of that line
- **THEN** it gets the values of line 2 only, and the column values of lines 1 and 3 are unchanged

#### Scenario: Line the file does not have
- **WHEN** an embedded script runs with line 7 on a file with the lines 0 to 2 and reads the range of line 7
- **THEN** the read is rejected with an error naming line 7 and the lines 0, 1 and 2

### Requirement: Embedded script output and errors

Text an embedded script prints SHALL be shown in the status bar line by line while the script started from the
script panel runs, as for command-line scripts. Text printed by a thread the script started SHALL be taken as output
of the script while it is the only embedded script that runs, and SHALL go to the application log while several
run. Text printed after the script ended SHALL NOT be shown as its output. When the script fails, the error SHALL
name the script and show the Python exception type and message with the last lines the script printed, and the
application log SHALL contain the failure with the Python stack.

#### Scenario: Output of a running script
- **WHEN** an embedded script prints a line and then keeps working
- **THEN** the line is shown before the script ends

#### Scenario: Exception in the script
- **WHEN** an embedded script prints a line and then raises `ValueError("window too large")`
- **THEN** the error shows `ValueError` and "window too large" with the printed line, and the log contains the
  failure

#### Scenario: Thread output while two scripts run
- **WHEN** two embedded scripts run at the same time and a thread started by the first one prints a line
- **THEN** the line is not shown as output of the second script and is written to the application log

### Requirement: Script dependencies are installed once per run, one run at a time

The dependencies of a script SHALL be checked before the script processes each file and SHALL be installed only when
a module of the script cannot be imported, so a run on several files installs them once. While one run installs or
checks packages, another run SHALL wait until it finishes before it touches the packages.

#### Scenario: Apply to all on three files
- **WHEN** the user runs a command-line script whose packages are not installed with "Apply to all" on three CSV
  files
- **THEN** the installer output is shown before the first file and nothing is installed before the second and third

#### Scenario: Panel and agent start scripts together
- **WHEN** the user runs one script from the panel and an agent runs another script through MCP while the first is
  installing packages
- **THEN** the second run installs its packages after the first finished installing, and both scripts run

### Requirement: Script description declares an embedded run

A script description SHALL select an embedded run, inside GeoHammer, with the field `"embedded": true`. A
description without the field or with `"embedded": false` SHALL run the script as a separate Python process that
gets the file and the parameters as command-line arguments. The description SHALL NOT select the kind of input.

#### Scenario: Description without the field
- **WHEN** a script description has no `embedded` field
- **THEN** the script runs as a separate process exactly as before

#### Scenario: Embedded script
- **WHEN** a script description sets `"embedded": true` and the user runs the script on a CSV file
- **THEN** the script runs inside GeoHammer and reads the rows of the file

### Requirement: Cancelling a run does not stop the running embedded script

A running embedded script SHALL NOT be stopped. Cancelling its run SHALL end the run at once as cancelled and free
its files; the remaining files SHALL NOT be processed, and the changes the script makes to the current file until it
ends SHALL stay in the file, each changing call of the app API as its own undo frame. The next embedded run SHALL
work normally.

#### Scenario: Cancel during an embedded script
- **WHEN** the user cancels a run of an embedded script on several files while it processes the first file
- **THEN** the run ends as cancelled at once, the script finishes the first file and the other files are not processed

#### Scenario: Run after cancel
- **WHEN** the user cancels an embedded script and then runs it again
- **THEN** the second run completes normally

### Requirement: A failed file stops the run

When the script fails on a file, the run SHALL stop: the remaining files SHALL NOT be processed and an error SHALL be
shown with the last lines of the script output before the failure. A file a process script failed on SHALL stay
unchanged. The changes an embedded script made to a file before it failed SHALL stay in the file. The files processed
before the failure SHALL keep their changes and the undo frames of them.

#### Scenario: Script fails on the first of two files
- **WHEN** the user runs a script on two files and the script exits with an error on the first file
- **THEN** the second file is not processed and the error shows the output of the script on the first file

#### Scenario: Embedded script fails after writing
- **WHEN** an embedded script writes a column to the file and then raises an error
- **THEN** the error is shown, the file has the column and one Undo removes it

#### Scenario: Process script fails after changing its copy
- **WHEN** a process script changes the copy of the file and then exits with an error
- **THEN** the error is shown, the open file is unchanged and no undo frame is added

### Requirement: Embedded scripts run on every file type

An embedded script SHALL run on CSV, GPR (SEG-Y, DZT), sonar and NMEA files its templates allow, on NMEA files
through MCP `run_script`. On every file type it SHALL work with the open file through the app API, with the series,
lines and marks of a data file and the samples of a GPR file, and SHALL NOT get a copy of the file.

#### Scenario: Script on an NMEA file
- **WHEN** an agent runs an embedded script offered for NMEA files that reads the altitude column
- **THEN** the script gets one value per row of the NMEA chart

#### Scenario: Script on a GPR file
- **WHEN** an embedded script runs on a SEG-Y file and reads its GPR summary
- **THEN** the script gets the summary of the open file, and no copy of the file is made

#### Scenario: Script on a sonar file
- **WHEN** an embedded script runs on an SVLog file and lists its series
- **THEN** the script gets the series of the open file

## REMOVED Requirements

### Requirement: Embedded scripts run one at a time in the background

**Reason**: Every run has its own thread and embedded scripts run at the same time; the requirement "Scripts run in
the background at the same time" replaces it.

**Migration**: None: a run that had to wait for another embedded script now starts at once.

### Requirement: Embedded script results on a file copy are loaded back like process script results

**Reason**: An embedded script gets no copy of the file on any file type; it changes the open file through the app
API. What is left for process scripts is in "Process script results are loaded back into the open file".

**Migration**: An embedded script that read or rewrote the copy of a GPR or sonar file uses the app API on the open
file instead.

### Requirement: Embedded script changes are undone in one step

**Reason**: A run adds no undo frame of its own; "Embedded script changes are undone call by call" replaces it.

**Migration**: A script whose changes have to be undone together runs them in one `withUndo` task.

### Requirement: A run does not start while another script runs on one of its files

**Reason**: Runs are no longer checked against each other, so that scripts can run at the same time and run other
scripts.

**Migration**: The script panel is disabled while its script runs on the selected file; an MCP call waits for a file
that another call holds.
