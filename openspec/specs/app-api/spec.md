# app-api Specification

## Purpose

Defines the rules shared by the app operations that a caller other than the user runs: an agent through the MCP
server today, a script embedded in the app later. It covers how open files, series, lines and scripts are addressed,
when an operation is complete, which changes can be undone and by whom, and what is rejected. What each operation
computes is defined by the capability of its feature.

## Requirements

### Requirement: Open file is addressed by its name or path

A caller SHALL address an open file by its file name or by its absolute path, in every operation on a file. An
operation on a file that is not open SHALL be rejected with an error that lists the paths of the open files, and
SHALL NOT open the file.

#### Scenario: File addressed by name
- **WHEN** `/data/survey.csv` is open and a caller reads the lines of `survey.csv`
- **THEN** the lines of `/data/survey.csv` are returned

#### Scenario: File addressed by path
- **WHEN** `/data/survey.csv` is open and a caller reads the lines of `/data/survey.csv`
- **THEN** the same lines are returned as for the name `survey.csv`

#### Scenario: File that is not open
- **WHEN** only `/data/survey.csv` is open and a caller reads the lines of `other.csv`
- **THEN** the operation is rejected, the error names `other.csv` and lists `/data/survey.csv`, and no file is opened

#### Scenario: No open files
- **WHEN** no file is open and a caller runs an operation on a file
- **THEN** the operation is rejected with an error that no files are open

### Requirement: File is opened without dialogs

Opening a file through the API SHALL NOT show dialogs in the app. The operation SHALL return when the file is open
and is the active file. A file that is already open SHALL be made the active file and SHALL NOT be read again, so
its unsaved changes are kept. A path that is a folder or does not exist SHALL be rejected. A file that cannot be
opened SHALL fail the operation with the reason, a CSV file that matches no template included.

#### Scenario: File opened
- **WHEN** a caller opens `/data/survey.csv`, which matches a template
- **THEN** the operation returns after the file is listed among the open files and is the active file

#### Scenario: File already open with unsaved changes
- **WHEN** `/data/survey.csv` is open with unsaved changes and a caller opens it again
- **THEN** the file becomes the active file, no confirmation is shown and its unsaved changes are kept

#### Scenario: CSV without a template
- **WHEN** a caller opens a CSV file that matches no template
- **THEN** the operation fails, the template editor is not shown and the file is not open

#### Scenario: Folder
- **WHEN** a caller opens a path that is a folder
- **THEN** the operation is rejected with an error that a file is expected

### Requirement: Changing operation returns when the change is shown

An operation that changes a file SHALL return after the change is applied. When it returns, the chart and the map of
the file SHALL show the change and the file SHALL be marked as unsaved.

#### Scenario: Values set in a series
- **WHEN** a caller sets values of a series and the operation returns
- **THEN** the chart of the series shows the new values and the file is marked as unsaved

#### Scenario: File cropped
- **WHEN** a caller crops a file to a polygon and the operation returns
- **THEN** the chart and the map track of the file show only the values inside the polygon

### Requirement: File version changes with every modification

Every open file SHALL have a version in its summary. The version SHALL change with every modification of the file,
whoever makes it, and a version SHALL NOT be used again for another state. Undoing a modification SHALL give the
file the version it had before that modification.

#### Scenario: Modification in the app
- **WHEN** a caller reads the summary of a file, the user removes a line of the file in the app, and the caller reads
  the summary again
- **THEN** the second summary has a different version

#### Scenario: Undo restores the version
- **WHEN** a file has version V, a caller sets values in it and then undoes that modification
- **THEN** the summary of the file has version V

### Requirement: Series, line and script are addressed by name or index

A series SHALL be addressed by its name, a survey line by its line index and a script by its file name, with or
without the `.py` extension. An operation that addresses a series, a line or a script that does not exist SHALL be
rejected; the error for a line SHALL list the line indices of the file and the error for a script SHALL list the
available scripts.

#### Scenario: Unknown series
- **WHEN** a caller reads values of the series `Depth` of a file that has no such series
- **THEN** the operation is rejected with an error that names `Depth`

#### Scenario: Unknown line
- **WHEN** a file has lines 0, 1 and 2 and a caller removes line 7
- **THEN** the operation is rejected, the error lists 0, 1 and 2, and the file is unchanged

#### Scenario: Script named without the extension
- **WHEN** the script `despike.py` is available and a caller addresses the script `despike`
- **THEN** the script `despike.py` is used

### Requirement: Values are addressed by index ranges

Values of a file SHALL be addressed by their index in the file, counted from 0; in a GPR file a value is a trace. A
range of values SHALL include its start and exclude its end. Reading or writing a range that is not inside the file
SHALL be rejected.

#### Scenario: Range read
- **WHEN** a caller reads the range from 10 to 13 of a series
- **THEN** the values with indices 10, 11 and 12 are returned

#### Scenario: Range outside the file
- **WHEN** a file has 100 values and a caller reads the range from 90 to 110 of a series
- **THEN** the operation is rejected

#### Scenario: Write past the end
- **WHEN** a file has 100 values and a caller sets 20 values of a series starting at index 90
- **THEN** the operation is rejected and no value is changed

### Requirement: Series values are read and written as numbers

Reading a range of a series SHALL return a number for every value that is a number and an empty value for a value
that is empty or is not a number. Setting values of a series SHALL take numbers and empty values, and an empty value
SHALL clear the value in the file. Statistics of a range SHALL count the empty and non-numeric values and SHALL be
computed over the numbers only; when the range has no numbers, the statistics SHALL have no minimum, maximum, mean or
percentiles. A decimated read SHALL split the range into buckets of consecutive values of the requested size and
return one aggregate per bucket (mean, minimum, maximum or first), and an empty value for a bucket without numbers.

#### Scenario: Values with gaps
- **WHEN** a series holds 5, an empty value and 7 at indices 0 to 2 and a caller reads the range from 0 to 3
- **THEN** 5, an empty value and 7 are returned

#### Scenario: Statistics with gaps
- **WHEN** a caller reads the statistics of that range
- **THEN** one empty value is counted, the minimum is 5, the maximum is 7 and the mean is 6

#### Scenario: Text value
- **WHEN** a series holds the text `abc` at index 0 and a caller reads the range from 0 to 1
- **THEN** an empty value is returned

#### Scenario: Value cleared
- **WHEN** a series holds 5 and 7 at indices 0 and 1 and a caller sets 6 and an empty value starting at index 0
- **THEN** the series holds 6 at index 0 and an empty value at index 1

#### Scenario: Decimated read
- **WHEN** a series holds 1, 3, 5, 7 and two empty values at indices 0 to 5 and a caller reads the range from 0 to 6
  decimated by mean with a bucket size of 2
- **THEN** 2, 6 and an empty value are returned

### Requirement: Data changes can be undone in the app

A change of file data made through the API SHALL be added to the undo history of the app as one step, so the user
can undo it in the app. This applies to setting series values, creating and removing a series, importing a CSV,
splitting, merging and removing lines, cropping to a polygon or to ranges, cropping GPR samples, removing the GPR
background and running a script that changes the file. Applying a series filter, adding and removing marks, building
a grid and changing the display options of a grid SHALL NOT add an undo step.

#### Scenario: User undoes a change made through the API
- **WHEN** a caller crops a file to ranges and the user then uses Undo in the app
- **THEN** the file has the values and lines it had before the crop

#### Scenario: Crop to ranges is one step
- **WHEN** a caller crops a file to five ranges and the user uses Undo once
- **THEN** the whole crop is undone

#### Scenario: Filter adds no undo step
- **WHEN** a caller removes a line, then applies a low-pass filter to a series, and the user uses Undo once
- **THEN** the step that is undone is the removal of the line: the line is restored

### Requirement: Failed change leaves the file unchanged

When creating a series, setting series values, removing a series or importing a CSV fails, the file SHALL have the
data it had before the operation, and no undo step SHALL be added.

#### Scenario: Too many initial values
- **WHEN** a caller creates a series in a file of 100 values and passes 150 initial values
- **THEN** the operation is rejected and the file has no new series

#### Scenario: Import with a wrong row count
- **WHEN** a caller imports a CSV of 90 rows into a file of 100 values
- **THEN** the operation is rejected, no series is created or changed and no undo step is added

### Requirement: Files are held for one caller at a time

A caller SHALL be able to hold a set of open files while it runs operations on them. While files are held, another
caller that asks for any of them SHALL wait, and SHALL be rejected with an error that the file is busy when the wait
ends before the file is free. A caller SHALL get all the files it asks for or none of them. The summary of a file
SHALL show that the file is held by another caller. Holding a file SHALL NOT block the user's actions on it in the
app.

#### Scenario: Second caller waits
- **WHEN** caller A holds a file for an import and caller B asks for the same file
- **THEN** B waits and runs its operation after A's import is complete

#### Scenario: File stays busy
- **WHEN** caller A holds a file for a script that runs for several minutes and caller B asks for the file
- **THEN** B is rejected with an error that the file is busy and the file is unchanged by B

#### Scenario: User edits a held file
- **WHEN** a caller holds a file and the user splits a line of the file in the app
- **THEN** the line is split without waiting

### Requirement: Caller undoes only its own last modification

A caller that holds files under its name SHALL be recorded as the author of the undo steps added while it holds them.
An undo requested by a caller SHALL undo the newest step of the undo history only when that caller is its author, and
SHALL report the files it restored. Otherwise nothing SHALL be undone, whichever file the newest step belongs to.

#### Scenario: Own modification undone
- **WHEN** caller A removes a line of a file and then requests an undo
- **THEN** the line is restored and the file is reported as restored

#### Scenario: Several own modifications
- **WHEN** caller A splits a line, then removes a series, and requests an undo twice
- **THEN** the series is restored first and the line split is undone second

#### Scenario: Later modification by the user
- **WHEN** caller A removes a line of file X, the user then crops file Y in the app, and A requests an undo
- **THEN** nothing is undone and both files stay as they are

#### Scenario: Modification of another caller
- **WHEN** caller B made the newest modification and caller A requests an undo
- **THEN** nothing is undone

### Requirement: Read-only series is protected from edits

Setting values of a read-only series and removing a read-only series SHALL be rejected. Importing a CSV SHALL
overwrite a read-only series whose header it has.

#### Scenario: Values set in a read-only series
- **WHEN** a caller sets values of the read-only series `Latitude`
- **THEN** the operation is rejected and the series is unchanged

#### Scenario: Read-only series removed
- **WHEN** a caller removes the read-only series `Latitude`
- **THEN** the operation is rejected and the series stays in the file

#### Scenario: Read-only series imported
- **WHEN** a caller imports a CSV that has a `Latitude` column into a file whose `Latitude` series is read-only
- **THEN** the series has the values of the CSV

### Requirement: Marks are added and removed by value index

Adding marks SHALL place a mark at each given value index and SHALL skip an index that already has a mark or is
outside the file. Removing marks SHALL remove the marks at the given indices, or all marks of the file when no
indices are given. Both SHALL return the number of marks they added or removed, SHALL work on data files and GPR
files, and SHALL show the result on the chart and the map. A read of the mark series of a data file SHALL reflect the
marks at once. Listing the marks SHALL return the indices of the marked values in ascending order.

#### Scenario: Marks added
- **WHEN** a file of 100 values has a mark at index 5 and a caller adds marks at 5, 20 and 300
- **THEN** one mark is added, at index 20, and 1 is returned

#### Scenario: All marks removed
- **WHEN** a file has three marks and a caller removes marks without indices
- **THEN** the file has no marks and 3 is returned

#### Scenario: Mark series after adding
- **WHEN** a caller adds a mark at index 20 of a data file and then reads the mark series from 19 to 22
- **THEN** 0, 1 and 0 are returned

#### Scenario: Marks listed
- **WHEN** a caller adds marks at 250 and 10 to a file without marks and lists the marks
- **THEN** 10 and 250 are returned

### Requirement: Line edits are checked before they run

Splitting a line at a value index SHALL make that value the start of a new line, and SHALL be rejected when the index
is outside the file or is already the start of a line. Merging a line with the next one SHALL be rejected for the
last line of the file. Cropping to ranges SHALL keep the given ranges, each as one line, and remove all other values;
it SHALL be rejected when no ranges are given, a range is empty or outside the file, the ranges are not in ascending
order or overlap, or the file has no line column. Cropping to a polygon SHALL keep the values inside the polygon and
SHALL be rejected for fewer than three vertices. A rejected edit SHALL leave the file unchanged.

#### Scenario: Line split
- **WHEN** line 0 of a file covers values 0 to 99 and a caller splits it at index 40
- **THEN** line 0 covers values 0 to 39 and the next line starts at index 40

#### Scenario: Split at a line start
- **WHEN** a line starts at index 100 and a caller splits at index 100
- **THEN** the operation is rejected and the lines are unchanged

#### Scenario: Last line merged
- **WHEN** a file has lines 0, 1 and 2 and a caller merges line 2 with the next line
- **THEN** the operation is rejected and the lines are unchanged

#### Scenario: Crop to ranges
- **WHEN** a file has 1000 values and a caller crops it to the ranges from 100 to 300 and from 500 to 800
- **THEN** the file has 500 values in two lines, of 200 and 300 values

#### Scenario: Overlapping ranges
- **WHEN** a caller crops a file to the ranges from 100 to 300 and from 250 to 400
- **THEN** the operation is rejected and the file is unchanged

#### Scenario: Polygon of two vertices
- **WHEN** a caller crops a file to a polygon of two vertices
- **THEN** the operation is rejected and the file is unchanged

### Requirement: Operations are rejected on files of another type

The GPR operations (the GPR summary, reading samples, removing the background, cropping samples) SHALL be rejected on
a file that is not a GPR file. Exporting and importing a CSV, applying a series filter, selecting a series and
removing a series SHALL be rejected on a GPR file. Marks, lines and crops SHALL work on files of every type.

#### Scenario: GPR operation on a data file
- **WHEN** a caller removes the GPR background of a CSV file
- **THEN** the operation is rejected with an error that the file is not a GPR file

#### Scenario: CSV export of a GPR file
- **WHEN** a caller exports a GPR file to CSV
- **THEN** the operation is rejected and no CSV is written

#### Scenario: Marks on a GPR file
- **WHEN** a caller adds a mark at trace 50 of a GPR file
- **THEN** the mark is placed at trace 50

### Requirement: Series filter writes its result to a new series

A series filter (low-pass, time lag, running median) SHALL write its result to a series named after the source
series with the suffix of the filter (`_LPF`, `_LAG`, `_RM`), SHALL leave the source series unchanged and SHALL
return the result series. Applying a filter to its own result series SHALL filter the source series again and replace
the result. A time lag of N SHALL give the result at index i the source value at index i + N. A negative low-pass
length and a running median window below 1 SHALL be rejected.

#### Scenario: Filter applied
- **WHEN** a caller applies a running median with a window of 5 to the series `TMI`
- **THEN** the series `TMI_RM` holds the result, `TMI` is unchanged and `TMI_RM` is returned

#### Scenario: Filter applied to its result
- **WHEN** `TMI_RM` exists and a caller applies a running median with a window of 9 to `TMI_RM`
- **THEN** `TMI_RM` holds the running median of `TMI` with a window of 9, and no `TMI_RM_RM` series is created

#### Scenario: Positive time lag
- **WHEN** a caller applies a time lag of 3 to the series `TMI`
- **THEN** the value of `TMI_LAG` at index 10 is the value of `TMI` at index 13

#### Scenario: Zero window
- **WHEN** a caller applies a running median with a window of 0
- **THEN** the operation is rejected and no series is created

### Requirement: Grid is built for one series of one file

Building a grid SHALL take a series, a cell size and a blanking distance, both positive, SHALL show the grid on the
map and SHALL return the series, the parameters and the width and height of the grid in cells. It SHALL be rejected
when no grid can be built, because the series has no values or the data extent is smaller than the cell size. The
display options of the grid of a series (the bounds of the color scale, analytic signal, hill shading, smoothing,
palette and color ramp) SHALL be read and changed without rebuilding the grid; before they are changed they SHALL
have the values saved for the series, with a color scale that spans the values of the series when no bounds are
saved. A color scale whose lower bound is above its upper bound SHALL be rejected.

#### Scenario: Grid built
- **WHEN** a caller builds a grid of `TMI` with a cell size of 1 m and a blanking distance of 5 m
- **THEN** the grid is shown on the map and the result has `TMI`, 1 m, 5 m and the grid size in cells

#### Scenario: Series without values
- **WHEN** a caller builds a grid of a series that has only empty values
- **THEN** the operation is rejected and the file keeps the grid it had

#### Scenario: Default display options
- **WHEN** a series has values from 48000 to 52000 and no saved color scale, and a caller reads the display options
  of its grid
- **THEN** the bounds of the color scale are 48000 and 52000

#### Scenario: Inverted color scale
- **WHEN** a caller sets a color scale with a lower bound of 10 and an upper bound of 5
- **THEN** the operation is rejected and the display options are unchanged

### Requirement: Script run returns the outcome of the script

Running a script on open files SHALL return after the script has finished and its changes are loaded into the files.
The result SHALL say whether the script succeeded and SHALL hold the text the script printed, cut to its end when it
is long, and the reason of a failure. A script that fails SHALL NOT fail the operation. The operation SHALL be
rejected before the script starts when a required parameter has no value, a value is given for a hidden parameter,
the script does not apply to the template of a file, a file is already processed by another script, or an embedded
script runs an embedded script.

#### Scenario: Script succeeds
- **WHEN** a caller runs a script that changes a file and prints `done`
- **THEN** the operation returns after the file shows the change, and the result says the script succeeded and holds
  `done`

#### Scenario: Script fails
- **WHEN** a caller runs a script that exits with an error
- **THEN** the operation does not fail: it returns a result that says the script failed and holds the reason

#### Scenario: Script of another template
- **WHEN** a caller runs a script that applies only to the template `MagNIMBUS` on a file of another template
- **THEN** the operation is rejected and the script is not started

#### Scenario: Missing required parameter
- **WHEN** a caller runs a script without a value for one of its required parameters
- **THEN** the operation is rejected and the script is not started

#### Scenario: Hidden parameter
- **WHEN** a caller runs a script with a value for one of its hidden parameters
- **THEN** the operation is rejected with an error naming the parameter and the script is not started

#### Scenario: Embedded script runs an embedded script
- **WHEN** a running embedded script runs another embedded script on any open file
- **THEN** the operation is rejected, and the calling script can go on
