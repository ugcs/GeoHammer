# script-execution Specification

## Purpose

Defines which values a Python script receives when it runs on open files, how GeoHammer resolves them for each
processed file, and which of them users and agents may set.

## Requirements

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

### Requirement: Hidden parameters are not set by users or agents

A parameter declared with `"visible": false` SHALL NOT be shown in the script panel, its value SHALL NOT be stored
between runs, it SHALL NOT be listed by the MCP script tools, and a run request that sets it SHALL be rejected. Its
value SHALL be resolved by GeoHammer for each processed file.

#### Scenario: Hidden parameter in the panel
- **WHEN** the user selects a script with a hidden parameter in the script panel
- **THEN** no input is shown for that parameter

#### Scenario: Agent sets a hidden parameter
- **WHEN** an agent runs a script through MCP and passes a value for a hidden parameter
- **THEN** the run is rejected with an error naming the parameter and the script does not start

#### Scenario: Hidden parameter with a default value
- **WHEN** a hidden parameter is neither a semantic column nor an original path and declares a default value
- **THEN** the script receives the default value on every run

### Requirement: Parameter visibility defaults

A parameter without the `visible` field SHALL be hidden when it is a semantic column or an original path parameter and
visible otherwise.

#### Scenario: Regular parameter without the flag
- **WHEN** a DOUBLE parameter omits `visible`
- **THEN** it is shown in the script panel

#### Scenario: Semantic column without the flag
- **WHEN** a COLUMN_NAME parameter declares a semantic and omits `visible`
- **THEN** it is not shown in the script panel

### Requirement: Semantic column parameters

A COLUMN_NAME parameter that declares a semantic (Line, Latitude, Longitude, Altitude, Altitude AGL, TMI, Mark) SHALL
receive, for each processed file, the header of the column that has this semantic in that file. When the file has no
such column, the parameter SHALL receive the semantic name itself.

#### Scenario: Template names the column differently
- **WHEN** a script with a hidden Latitude column parameter runs on a file whose template maps latitude to column `lat`
- **THEN** the script receives `lat` for that parameter

#### Scenario: Several files with different templates
- **WHEN** a script with a hidden Latitude column parameter runs on all files, one mapping latitude to `lat` and one to
  `Latitude`
- **THEN** the first run receives `lat` and the second receives `Latitude`

#### Scenario: File without the semantic column
- **WHEN** a script with a Latitude column parameter runs on a file that has no latitude column
- **THEN** the script receives `Latitude` for that parameter

### Requirement: Visible semantic columns can be overridden

When a semantic column parameter is visible, the script panel SHALL preselect the column with that semantic in the
selected file, and the user or agent SHALL be able to choose another column. A value chosen by the user or agent SHALL be passed
as given; when no value is given, the value SHALL be resolved per processed file.

#### Scenario: Preselected column
- **WHEN** the user selects a script with a visible Latitude column parameter for a file mapping latitude to `lat`
- **THEN** the parameter input shows `lat` selected

#### Scenario: Agent omits a visible semantic column
- **WHEN** an agent runs the script through MCP without a value for a visible Latitude column parameter
- **THEN** the script receives the latitude column of the processed file

### Requirement: Original path parameter

A parameter of type ORIGINAL_PATH SHALL receive, for each processed file, the absolute path of the source file that
is open in GeoHammer, not the path of its temporary copy. An ORIGINAL_PATH parameter SHALL always be hidden.

#### Scenario: Original path of a processed file
- **WHEN** a script with an original path parameter runs on `/data/survey/flight_01.sgy`
- **THEN** the script receives `/data/survey/flight_01.sgy` for that parameter

#### Scenario: Original path declared visible
- **WHEN** a script description declares an ORIGINAL_PATH parameter with `"visible": true`
- **THEN** the script is reported as having invalid metadata and cannot be run

### Requirement: Output files are named after the source file

Bundled scripts that create output files SHALL name them after the source file, keeping its full name stem.

#### Scenario: Source name with a timestamp
- **WHEN** the RSS processing script runs on `survey_20261009123456.sgy`
- **THEN** the created CSV is named `survey_20261009123456_processed.csv`

### Requirement: RSS results are written next to the source file

The RSS processing script SHALL write its CSV to the folder of the source SGY file and SHALL NOT ask for an output
folder.

#### Scenario: RSS processing run
- **WHEN** the user runs the RSS processing script on `/data/rss/line_3.sgy`
- **THEN** the script panel shows no output folder input and the CSV is written to `/data/rss/line_3_processed.csv`

### Requirement: Script list includes scripts added while running

When the user opens the script dropdown in the script panel, the dropdown SHALL list the scripts present in the
application `scripts` folder and in the user scripts folder at that moment, filtered by the selected file's template
and the current operating system as before. No restart and no change of the selected file SHALL be needed to see a
newly added script.

#### Scenario: Script copied into the folder
- **WHEN** the user copies `my_filter.py` and `my_filter.json` into the user scripts folder while GeoHammer runs and
  then opens the script dropdown
- **THEN** the dropdown lists `my_filter`

#### Scenario: Script created by an agent
- **WHEN** an agent creates a script through MCP `create_script` for the template of the selected file and the user
  then opens the script dropdown
- **THEN** the dropdown lists the new script

#### Scenario: Script removed from the folder
- **WHEN** a script's files are deleted from the folder they were in and the user opens the script dropdown
- **THEN** the dropdown no longer lists that script

### Requirement: Reloading the script list keeps the current selection

Reloading the script list SHALL keep the selected script selected while it is still present in one of the scripts
folders, and SHALL keep the values entered in its parameter inputs. When the selected script is no longer present,
the selection SHALL be cleared.

#### Scenario: Entered values survive opening the dropdown
- **WHEN** the user selects a script, changes one of its parameter values and opens the script dropdown again without
  choosing another script
- **THEN** the same script stays selected and the changed value is still shown

#### Scenario: Selected script deleted
- **WHEN** the selected script's files are deleted from the folder they were in and the user opens the script
  dropdown
- **THEN** no script is selected and no parameter inputs are shown

### Requirement: Unreadable script description does not hide other scripts

A script whose JSON description cannot be read SHALL be left out of the scripts offered in the script panel and by
the MCP script tools, and SHALL be logged as a warning naming the file. The other scripts SHALL stay available, and
no error dialog SHALL be shown for it.

#### Scenario: Malformed description in the folder
- **WHEN** `broken.json` in the `scripts` folder is not valid JSON and the user opens the script dropdown
- **THEN** the dropdown lists every other script for the selected file and no error dialog is shown

#### Scenario: Agent lists scripts
- **WHEN** an agent calls MCP `list_scripts` while `broken.json` is not valid JSON
- **THEN** the call succeeds and returns every other script

### Requirement: Bundled CSV scripts reject input without the header on the first line

A bundled script that reads its input as a CSV table SHALL check the first lines of the file before reading it. When
the first line is empty or starts with `%` or `#`, when it has no separator while the next line has, or when its
values look like data instead of column names, the script SHALL stop with an error that names the file and the
reason, and SHALL NOT change the file.

#### Scenario: Marker line before the header
- **WHEN** the user runs "Export as Geosoft (Oasis montaj) database" on a MagDrone ASC RTR file whose first line is
  `Raw track data`
- **THEN** the script fails with an error saying that a line precedes the header, instead of "no numeric columns to
  export"

#### Scenario: Comment lines before the header
- **WHEN** the user runs data decimation on a MagDrone ASC file that starts with `%` comment lines
- **THEN** the script fails with an error saying that comment lines precede the header, and the file data is unchanged

#### Scenario: Header in a comment line
- **WHEN** the user runs data decimation on an RTKLib position file
- **THEN** the script fails with an error saying that comment lines precede the header

#### Scenario: No header line
- **WHEN** the user runs data decimation on a comma-separated file whose first line holds numbers
- **THEN** the script fails with an error saying that the file has no header line

#### Scenario: File with the header on the first line
- **WHEN** the user runs data decimation on a file whose first line is its header
- **THEN** the script reads and decimates it as before

### Requirement: Geosoft export reads the separator of the file

The Geosoft export SHALL read the file with the separator used in it, so that files separated by tabs or semicolons
are exported with all their numeric columns.

#### Scenario: Tab-separated file
- **WHEN** the user exports a tab-separated MagDrone ASC file with the header on the first line to a Geosoft database
- **THEN** the database contains a channel for every numeric column of the file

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

### Requirement: Scripts are found in the user and application folders

The system SHALL offer scripts from the application `scripts` folder and from the user scripts folder, in the script
panel and in the MCP script tools. The user scripts folder SHALL be the folder chosen in settings. The system SHALL
create it at startup when it does not exist. An empty or missing folder SHALL NOT prevent scripts of the other folder
from being offered.

#### Scenario: Script in the user folder
- **WHEN** `my_filter.py` and `my_filter.json` are in the user scripts folder and a file of a matching template is
  selected
- **THEN** the script dropdown lists `my_filter` and running it executes the file from the user scripts folder

#### Scenario: User scripts folder created at startup
- **WHEN** the application starts and the user scripts folder does not exist
- **THEN** the folder exists after startup and the built-in scripts are offered

#### Scenario: Script survives a reinstall
- **WHEN** a script is in the user scripts folder and the application folder is replaced by a reinstall
- **THEN** the script is still offered after the next start

### Requirement: Built-in scripts are listed before user scripts

The script panel and MCP `list_scripts` SHALL list built-in scripts first and then scripts found only in the user
scripts folder.

#### Scenario: Order of the list
- **WHEN** the user scripts folder has `my_filter` and the application folder has built-in scripts
- **THEN** `my_filter` is listed after all built-in scripts

### Requirement: User script replaces the built-in script with the same file name

A script in the user scripts folder SHALL replace the built-in script with the same script file name. The system
SHALL list such a script once, in the place of the built-in script, with the description from the user scripts
folder, and SHALL run and return to agents the file from the user scripts folder. Built-in scripts with other file
names SHALL stay available.

#### Scenario: Same file name in both folders
- **WHEN** the user scripts folder and the application folder both have `data_decimation.py` with its description
- **THEN** the script is listed once, in the place of the built-in script, and running it executes the file from the
  user scripts folder

#### Scenario: Agent reads a replaced script
- **WHEN** an agent requests the source of a script that exists in both folders
- **THEN** the source from the user scripts folder is returned

#### Scenario: User copy deleted
- **WHEN** the user copy of a built-in script is deleted and the user opens the script dropdown
- **THEN** the built-in script is listed and runs again

### Requirement: Scripts folder is shown and changed in settings

The "Paths" tab of the settings window SHALL show the user scripts folder and SHALL let the user change it by
typing a path or choosing a folder. The default folder SHALL be `.geohammer/scripts` in the user's home directory.
When the settings are saved with another folder, the system SHALL use it without a restart and in later sessions. An
empty value SHALL select the default folder, and an empty field SHALL show the default folder as a hint.

#### Scenario: Default folder shown
- **WHEN** the user opens the "Paths" tab and has never changed the scripts folder
- **THEN** the field shows the `.geohammer/scripts` folder in the user's home directory

#### Scenario: Folder changed
- **WHEN** the user chooses another existing folder that has a script, saves the settings and opens the script
  dropdown
- **THEN** the dropdown lists that script and no longer lists scripts of the previous folder

#### Scenario: Folder kept between sessions
- **WHEN** the user changed the scripts folder, saved the settings and restarted the application
- **THEN** user scripts are read from the chosen folder and the "Paths" tab shows it

#### Scenario: Empty value
- **WHEN** the user clears the field and saves the settings
- **THEN** the default folder is used and is created when it does not exist

#### Scenario: Empty field hints the default folder
- **WHEN** the scripts folder field is empty
- **THEN** it shows the default folder as a hint

### Requirement: Invalid scripts folder is rejected

The settings window SHALL reject a new scripts folder that is not an existing folder: an error SHALL be shown and the
settings SHALL NOT be saved. A stored scripts folder that is not a valid path SHALL NOT prevent the application from
starting: the default folder SHALL be used.

#### Scenario: Folder does not exist
- **WHEN** the user enters a path that is not an existing folder and saves the settings
- **THEN** an error is shown and the scripts folder is not changed

#### Scenario: Unreadable stored value
- **WHEN** the stored scripts folder is not a valid path on this computer and the application starts
- **THEN** the application starts and uses the default folder

### Requirement: Files of a previous scripts folder stay in place

Changing the scripts folder SHALL NOT move or delete files of the previous folder or of the application folder.

#### Scenario: Files of the previous folder
- **WHEN** the user changes the scripts folder
- **THEN** the files in the previous folder are left as they are and are no longer offered

### Requirement: User scripts can import the shipped helper modules

A script run from the user scripts folder SHALL be able to import the Python modules shipped in the application
`scripts` folder. A module next to the script SHALL take precedence over a shipped module of the same name.

#### Scenario: Copy of a built-in script
- **WHEN** a built-in script that imports `script_utils` is copied to the user scripts folder without
  `script_utils.py` and is run
- **THEN** the script runs and uses the shipped `script_utils`

#### Scenario: Own module of the same name
- **WHEN** the user scripts folder has its own `script_utils.py` next to the script and the script is run
- **THEN** the script uses the module from the user scripts folder

### Requirement: Created scripts are saved to the user scripts folder

A script created through MCP `create_script` SHALL be written to the user scripts folder. Creating a script with the
file name of a built-in script SHALL be allowed and SHALL replace that built-in script. A script that already exists
in the user scripts folder SHALL be overwritten only when overwriting is requested.

#### Scenario: Agent creates a script
- **WHEN** an agent creates `my_filter` through `create_script`
- **THEN** `my_filter.py` and `my_filter.json` are in the user scripts folder and the application `scripts` folder is
  unchanged

#### Scenario: Name of a built-in script
- **WHEN** an agent creates a script with the file name of a built-in script and no script of that name is in the
  user scripts folder
- **THEN** the script is created in the user scripts folder and replaces the built-in one

#### Scenario: Script exists in the user folder
- **WHEN** an agent creates a script whose name is already used in the user scripts folder without requesting
  overwrite
- **THEN** the script is not changed and an error says it already exists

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
giving a numpy array of numbers and the row of the first one. A NaN value SHALL be written as an empty value, and rows
without a given value SHALL keep theirs. Values beyond the last row SHALL fail the run.

#### Scenario: New column
- **WHEN** an embedded script writes a new column `Track_distance` in m
- **THEN** after the run the file has the column `Track_distance` with unit m, shown in the chart

#### Scenario: Wrong length
- **WHEN** an embedded script writes 1001 values to a 1000-row file
- **THEN** the run fails with an error and the file is unchanged

### Requirement: Embedded scripts set marks

An embedded script SHALL add marks at given rows and remove marks from given rows of the processed file.

#### Scenario: Marks set by the script
- **WHEN** an embedded script removes the mark of row 3 and adds marks at rows 5 and 70
- **THEN** after the run rows 5 and 70 are marked and row 3 is not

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

### Requirement: Agents run embedded scripts as the script panel does

MCP `run_script` SHALL run an embedded script with the same parameters, results and errors as a run from the script
panel.

#### Scenario: Agent runs the UXO anomaly marker
- **WHEN** an agent runs the UXO anomaly marker through MCP on a CSV file
- **THEN** the file gets the same marks as when the user runs it from the script panel with the same parameters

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
