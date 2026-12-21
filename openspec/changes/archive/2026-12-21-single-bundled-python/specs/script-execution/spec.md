# Spec Delta

## ADDED Requirements

### Requirement: Scripts use the bundled Python

Every script SHALL run with the CPython shipped with GeoHammer for Windows x86_64, Linux x86_64 and macOS arm64 as an
archive next to the application, and SHALL NOT use a system Python. Before the first run of any script the archive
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
- **WHEN** the archive for macOS arm64 is missing next to the application and the user runs a script on macOS arm64
- **THEN** the run fails with an error naming that archive and the file is unchanged

#### Scenario: Every release platform
- **WHEN** the user runs the UXO anomaly marker and the data decimation script in a release build on Windows x86_64,
  Linux x86_64 or macOS arm64
- **THEN** both scripts run

### Requirement: Embedded scripts run one at a time in the background

Embedded scripts SHALL run one at a time; a run requested while another embedded script runs SHALL start after it
ends. The map, the charts and the other tools SHALL stay usable while an embedded script runs.

#### Scenario: Two files at once
- **WHEN** the user runs an embedded script with "Apply to all" on two CSV files
- **THEN** the script runs on the first file and then on the second

### Requirement: Script dependencies are installed into the bundled Python

The packages a script requires SHALL be installed on its first run for the bundled Python, using the script's
requirements file or one generated from its imports. When they are already installed, a run SHALL NOT access the
network. When a module still cannot be imported after its packages were installed, the packages SHALL be reinstalled
once without asking the user; when the module still cannot be imported, the run SHALL fail with an error naming the
module and the requirements file.

#### Scenario: First run
- **WHEN** the user runs the UXO anomaly marker and scipy is not installed
- **THEN** scipy is installed into `~/.geohammer/python/macos-aarch64/`, the installer output is shown and the script
  runs

#### Scenario: Later run offline
- **WHEN** the user has run the UXO anomaly marker once and runs it again without network
- **THEN** the script runs without installing anything

#### Scenario: Broken package is repaired
- **WHEN** scipy is listed as installed but its files are incomplete and the user runs the UXO anomaly marker
- **THEN** scipy is reinstalled without a question and the script runs

#### Scenario: Wrong requirements
- **WHEN** a user script imports `geosoft` and its requirements file does not list a package that provides it
- **THEN** after one reinstall the run fails with an error naming `geosoft` and the requirements file

### Requirement: Script packages are kept in the user folder

Packages installed for scripts SHALL be placed in the user folder `~/.geohammer/python/<os>-<arch>/`, one set for
embedded and command-line scripts. A package installed for one script SHALL be available to every script. Installing
packages and running scripts SHALL NOT change the application folder. Installed packages SHALL stay available after
GeoHammer is reinstalled or updated, including when the update unpacks the Python again.

#### Scenario: Application folder unchanged
- **WHEN** the first run of the UXO anomaly marker installs scipy
- **THEN** the files in the application folder are the same as before the run

#### Scenario: Package installed for another script
- **WHEN** the UXO anomaly marker has installed scipy and the user runs a command-line script that requires only scipy
- **THEN** the command-line script runs without installing anything

#### Scenario: First command-line script run
- **WHEN** the user runs the data decimation script for the first time and numpy, pandas and scipy are not installed
- **THEN** they are installed into `~/.geohammer/python/<os>-<arch>/`, the installer output is shown and the script
  runs

#### Scenario: Packages kept after reinstall
- **WHEN** the user installs the same GeoHammer version again after running the UXO anomaly marker once
- **THEN** the UXO anomaly marker runs without installing anything

#### Scenario: Packages kept when the Python is unpacked again
- **WHEN** the shipped archive differs from the unpacked one and the user runs the UXO anomaly marker that ran before
- **THEN** the Python is unpacked again and the script runs without installing anything

### Requirement: Scripts use a supported numpy

Scripts SHALL get numpy from their requirements, installed into the user folder like other packages, within the
range the shipped Python supports, `>=2.5,<3`. When the requirements of a script need a numpy outside this range,
installing them SHALL fail with the installer output naming the conflict, and the script SHALL NOT run. When numpy is
not installed and an embedded script reads a column, the run SHALL fail with an error naming numpy.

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
- **THEN** the run fails with an error naming numpy and the file is unchanged

### Requirement: Embedded scripts read numeric columns

An embedded script SHALL read a numeric column of the processed file by header as a numpy array of 64-bit floats with
one value per row; an empty or non-numeric value SHALL read as NaN. A column with a given semantic SHALL be found by
its semantic in the list of columns. Reading a column the file does not have SHALL fail the run with an error naming
the column.

#### Scenario: Column by semantic
- **WHEN** an embedded script looks up the Latitude semantic in the list of columns of a file whose template maps
  latitude to `lat`, and reads that column
- **THEN** it gets the values of column `lat`

#### Scenario: Missing values
- **WHEN** a TMI value is empty in 3 rows of a 1000-row file and the script reads `TMI`
- **THEN** it gets 1000 values, 3 of them NaN

#### Scenario: Unknown column
- **WHEN** an embedded script reads column `TMI_X` that the file does not have
- **THEN** the run fails with an error naming `TMI_X` and the file is unchanged

### Requirement: Embedded scripts read the file structure

An embedded script SHALL read the list of columns of the processed file with header, unit and semantic of each
column, the line of each row, and the indexes of the marked rows.

#### Scenario: Marked rows
- **WHEN** rows 10 and 250 of the processed file are marked and the script reads the marks
- **THEN** it gets the indexes 10 and 250

### Requirement: Embedded scripts write numeric columns

An embedded script SHALL change the values of an existing numeric column or add a new numeric column with a unit,
giving one 64-bit float per row. A NaN value SHALL be written as an empty value. A number of values that differs from
the number of rows SHALL fail the run.

#### Scenario: New column
- **WHEN** an embedded script writes a new column `Track_distance` in m
- **THEN** after the run the file has the column `Track_distance` with unit m, shown in the chart

#### Scenario: Wrong length
- **WHEN** an embedded script writes 999 values for a 1000-row file
- **THEN** the run fails with an error and the file is unchanged

### Requirement: Embedded scripts set marks

An embedded script SHALL replace the marked rows it sees with the rows it gives.

#### Scenario: Marks set by the script
- **WHEN** an embedded script sets the marks to rows 5 and 70 on a file marked at row 3
- **THEN** after the run rows 5 and 70 are marked and row 3 is not

### Requirement: Line parameter limits embedded scripts to one line

When an embedded script has a line parameter, it SHALL read only the rows of the selected line, and the columns and
marks it writes SHALL apply only to those rows.

#### Scenario: Script on one line
- **WHEN** an embedded script with a line parameter runs on line 2 of a file with three lines and writes a column
- **THEN** the script reads the rows of line 2 only, and the column values of lines 1 and 3 are unchanged

### Requirement: Embedded script output and errors

Text an embedded script prints, from any of its threads, SHALL be shown in the status bar line by line while the
script runs, as for command-line scripts. Text printed after the script ended SHALL NOT be shown. When the script
fails, the error SHALL name the script and show the Python exception type and message after the lines the script
printed, and the application log SHALL contain the failure with the Python stack.

#### Scenario: Output of a running script
- **WHEN** an embedded script prints a line and then keeps working
- **THEN** the line is shown before the script ends

#### Scenario: Exception in the script
- **WHEN** an embedded script prints a line and then raises `ValueError("window too large")`
- **THEN** the error shows the printed line followed by `ValueError` and "window too large", and the log contains the
  failure

### Requirement: Scripts ignore the Python environment of the user

Python environment variables of the user environment that select another Python home or module path SHALL NOT affect
script runs, dependency installs or the requirements analysis. Command-line scripts SHALL still import the shipped
helper modules from the scripts folder.

#### Scenario: Foreign Python path in the environment
- **WHEN** GeoHammer is started with `PYTHONPATH` pointing to the packages of another Python and the user runs a
  command-line script
- **THEN** the script runs with the packages of the user folder only

#### Scenario: Shipped helper modules
- **WHEN** the user runs a copy of a built-in command-line script from the user scripts folder that imports
  `script_utils`
- **THEN** the script runs and uses the shipped `script_utils`

### Requirement: The Python for scripts is not configurable

Users and agents SHALL NOT choose the Python that runs scripts. The settings SHALL NOT show a Python executable
field, and agents SHALL NOT be offered a tool to read or set the Python path. A Python path saved by an earlier
GeoHammer version SHALL be ignored.

#### Scenario: Paths settings
- **WHEN** the user opens Settings → Paths
- **THEN** the tab shows the templates and scripts folders and no Python executable field

#### Scenario: Agent tools
- **WHEN** an agent lists the MCP tools of GeoHammer
- **THEN** no tool reads or sets the Python path

#### Scenario: Python path saved before the update
- **WHEN** the user had chosen a Python executable in an earlier version and runs a command-line script after the
  update
- **THEN** the script runs with the bundled Python

### Requirement: Script dependencies are installed once per run, one run at a time

The dependencies of a script SHALL be checked and installed once per run, before the script processes the first file,
also when the run processes several files. While one run installs or checks packages, another run SHALL wait until it
finishes before it touches the packages.

#### Scenario: Apply to all on three files
- **WHEN** the user runs a command-line script with "Apply to all" on three CSV files
- **THEN** the script output shows one dependency check before the first file and none before the second and third

#### Scenario: Panel and agent start scripts together
- **WHEN** the user runs one script from the panel and an agent runs another script through MCP while the first is
  installing packages
- **THEN** the second run installs its packages after the first finished installing, and both scripts run

### Requirement: Script description declares an embedded run

A script description SHALL select an embedded run, inside GeoHammer, with the field `"embedded": true`. A
description without the field or with `"embedded": false` SHALL run the script as a separate Python process that
gets the file and the parameters as command-line arguments. The description SHALL NOT select the kind of input; it
follows from the file type.

#### Scenario: Description without the field
- **WHEN** a script description has no `embedded` field
- **THEN** the script runs as a separate process exactly as before

#### Scenario: Embedded script
- **WHEN** a script description sets `"embedded": true` and the user runs the script on a CSV file
- **THEN** the script runs inside GeoHammer and reads the rows of the file

### Requirement: Cancelling a run does not stop the running embedded script

A running embedded script SHALL NOT be stopped. Cancelling its run SHALL end the run at once as cancelled and free
its files; the remaining files SHALL NOT be processed, and the changes the script makes to the current file until it
ends SHALL be undone by one undo step. The next embedded run SHALL work normally.

#### Scenario: Cancel during an embedded script
- **WHEN** the user cancels a run of an embedded script on several files while it processes the first file
- **THEN** the run ends as cancelled at once, the script finishes the first file and the other files are not processed

#### Scenario: Run after cancel
- **WHEN** the user cancels an embedded script and then runs it again
- **THEN** the second run completes normally

### Requirement: A failed file stops the run

When the script fails on a file, the run SHALL stop: the remaining files SHALL NOT be processed, an error SHALL be
shown with the last lines of the script output before the failure, and the files changed so far SHALL be undone by one
undo step, including the failed file when the script changed it before failing.

#### Scenario: Script fails on the first of two files
- **WHEN** the user runs a script on two files and the script exits with an error on the first file
- **THEN** the second file is not processed and the error shows the output of the script on the first file

#### Scenario: Embedded script fails after writing
- **WHEN** an embedded script writes a column to the file and then raises an error
- **THEN** the error is shown and one undo step restores the file

### Requirement: Generated requirements skip modules next to the script

When GeoHammer generates a requirements file for a script, the file SHALL NOT list a module imported from a Python
file in the script's directory. Local modules SHALL be recognized by the import name, before it is resolved to a
package name. Imports of the local modules SHALL NOT be collected. Other detected packages SHALL be kept.

#### Scenario: Script imports the bundled helper module
- **WHEN** a script that imports `script_utils` and `pandas` has no requirements file and `script_utils.py` lies in
  the script's directory
- **THEN** the generated requirements file lists `pandas` and does not list `script_utils` or `script-utils`
- **AND** installing the script's dependencies does not install the PyPI package `script-utils`

#### Scenario: Local module named like a package with another name
- **WHEN** a script imports `yaml` and `yaml.py` lies in the script's directory
- **THEN** the generated requirements file does not list `PyYAML`

#### Scenario: Imports of a local module
- **WHEN** a script imports `helpers`, and `helpers.py` in the script's directory imports `scipy`
- **THEN** the generated requirements file does not list `scipy`

### Requirement: Embedded scripts run on every file type

An embedded script SHALL run on CSV, GPR (SEG-Y, DZT), sonar and NMEA files its templates allow, on NMEA files
through MCP `run_script`. On CSV and NMEA files it SHALL read and write the rows, columns, lines and marks of the
chart. On GPR and sonar files it SHALL get the path of a temporary copy of the file in its own format, prepared as for
a command-line script. The kind of input SHALL depend only on the file type.

#### Scenario: Script on an NMEA file
- **WHEN** an agent runs an embedded script offered for NMEA files that reads the altitude column
- **THEN** the script gets one value per row of the NMEA chart

#### Scenario: Script on a GPR file
- **WHEN** an embedded script runs on a SEG-Y file without a line parameter
- **THEN** the script gets the path of a SEG-Y copy of the file and can read it

#### Scenario: Script on a sonar file
- **WHEN** an embedded script runs on an SVLog file
- **THEN** the script gets the path of an SVLog copy of the file and no rows

### Requirement: Embedded script results on a file copy are loaded back like process script results

After an embedded script that got a file copy ends without error and has no line parameter, the copy SHALL be loaded
back into the open file, with the same Undo step as for a command-line script: one Undo restores a GPR file. When the
script fails or is cancelled, the open file SHALL stay unchanged. The temporary copy SHALL be deleted in every case.

#### Scenario: Script rewrites the copy
- **WHEN** an embedded script removes every second trace of the SEG-Y copy
- **THEN** the open file shows half of the traces, is marked as unsaved, and Undo restores all traces

#### Scenario: Script with a line parameter
- **WHEN** an embedded script with a line parameter writes its own SEG-Y next to the source file
- **THEN** the open file is unchanged and no Undo step is added

#### Scenario: Script fails
- **WHEN** an embedded script changes the copy and then raises an exception
- **THEN** the open file is unchanged and the copy is deleted

### Requirement: Columns written to NMEA files last until the file is closed

A column an embedded script writes to an NMEA file SHALL stay in the file data until the file is closed and SHALL NOT
be written when the file is saved, the same as a column added by a filter. The source file and its meta SHALL NOT
store the column.

#### Scenario: NMEA file saved after a run
- **WHEN** an embedded script adds the column `Altitude_median` to an NMEA file, the user saves the file and opens it
  again
- **THEN** the file has no column `Altitude_median`

### Requirement: Embedded script parameters have their declared types

An embedded script SHALL get each declared parameter as a value of its declared type: an integer for INTEGER and
LINE_INDEX, a float for DOUBLE, a boolean for BOOLEAN, and a string for every other type. A parameter without a value
SHALL read as None. A value given for an undeclared parameter SHALL read as a string.

#### Scenario: Number and flag
- **WHEN** a script declares `threshold` as DOUBLE and `clear-marks` as BOOLEAN, and runs with threshold `5` and
  clear-marks unchecked
- **THEN** the script gets the float 5.0 and the boolean False

#### Scenario: Optional parameter left empty
- **WHEN** an optional INTEGER parameter is left empty
- **THEN** the script gets None for it

### Requirement: Embedded script changes are undone in one step

The columns and marks an embedded script writes SHALL go to the file as the script runs. When the run ends, whether it
succeeded, failed or was cancelled, and the script wrote anything, the file SHALL be marked as unsaved, the charts and
the map SHALL show the new data, and one Undo SHALL restore the file as it was before the run, for all files of one
"Apply to all" run.

#### Scenario: Undo after a run
- **WHEN** an embedded script adds two columns to a CSV file and the user then presses Undo
- **THEN** both columns are gone and the file data equals the data before the run

#### Scenario: Error after a write
- **WHEN** an embedded script writes a column and then raises an exception
- **THEN** the file has the column, and one Undo removes it

### Requirement: Embedded scripts remove rows on CSV and NMEA files

On CSV and NMEA files an embedded script SHALL be able to read the time of each row and remove rows of the processed
range. Removing rows SHALL remove their marks, keep the marks of the other rows on their rows, and renumber the lines
that remain when a line loses all its rows. One Undo SHALL restore the removed rows with their marks. An invalid
request SHALL fail the run with an error that names the problem and leave the file unchanged.

#### Scenario: Script removes rows
- **WHEN** an embedded script removes the rows of a CSV file with no value in a column
- **THEN** the chart shows the remaining rows with their marks and lines, the file is marked as unsaved, and one Undo
  restores the removed rows

#### Scenario: Script removes every row
- **WHEN** an embedded script removes all rows of a file
- **THEN** the run fails with an error and the file keeps its rows

### Requirement: Embedded scripts save chosen rows of CSV files

On CSV files an embedded script SHALL be able to save chosen rows of the processed range to a file in the format of
the open file. The saved file SHALL have all columns of the open file, the columns the script added included, and the
marks of the saved rows; the open file SHALL NOT change. An invalid request SHALL fail the run with an error that
names the problem.

#### Scenario: Script saves marked rows
- **WHEN** an embedded script saves the marked rows of a CSV file to a new file next to it
- **THEN** the new file has the marked rows with all columns of the open file and the open file is unchanged

### Requirement: Agents run embedded scripts as the script panel does

MCP `run_script` SHALL run an embedded script with the same parameters, results and errors as a run from the script
panel.

#### Scenario: Agent runs the UXO anomaly marker
- **WHEN** an agent runs the UXO anomaly marker through MCP on a CSV file
- **THEN** the file gets the same marks as when the user runs it from the script panel with the same parameters

### Requirement: A run does not start while another script runs on one of its files

When a script is run on files and another script is still running on any of them, the run SHALL NOT start on any
file, and an error SHALL name the running script and ask to wait for it to finish.

#### Scenario: Apply to all while a script runs on one file
- **WHEN** a script runs on one of two files with the same template and the user applies another script to all files
- **THEN** no file is processed by the second script and the error names the running script

## MODIFIED Requirements

### Requirement: Script inputs are declared in the script description

A process script SHALL receive, besides the path of the temporary copy of the processed file, only the parameters
declared in its JSON description. An embedded script SHALL receive no command line arguments; it SHALL receive the
declared parameters and its input through the global object `script_context`. GeoHammer SHALL NOT pass
column names or other values to scripts through environment variables.

#### Scenario: Script without declared parameters
- **WHEN** a process script declares no parameters and runs on a file
- **THEN** the script receives only the path of the copy of that file

#### Scenario: No column environment variables
- **WHEN** a script runs on a CSV file whose template defines a latitude column
- **THEN** the script environment contains no variable carrying that column name

#### Scenario: Embedded script parameters
- **WHEN** an embedded script declares an INTEGER parameter `window` and the user runs it with `101`
- **THEN** `script_context.params()` gives `101` for `window` and the script receives no command line arguments

### Requirement: Dependency reinstall reuses the existing requirements file

When a script's dependencies are reinstalled because a module cannot be imported, GeoHammer SHALL reinstall from the
script's existing requirements file and SHALL NOT regenerate or modify that file. A requirements file SHALL be
generated only when the script has none.

#### Scenario: Bundled script with a requirements file
- **WHEN** the dependencies of a bundled script that has a requirements file are reinstalled
- **THEN** the packages listed in that file are reinstalled and the file content is unchanged

#### Scenario: Script without a requirements file
- **WHEN** the dependencies of a script that has no requirements file are installed
- **THEN** a requirements file is generated for the script and its packages are installed

## REMOVED Requirements

### Requirement: Generated requirements exclude modules local to the script

**Reason**: Replaced by "Generated requirements skip modules next to the script", which runs the analysis on the
bundled Python.

**Migration**: None.
