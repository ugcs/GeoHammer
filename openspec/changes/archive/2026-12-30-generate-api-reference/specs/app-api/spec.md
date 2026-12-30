## ADDED Requirements

### Requirement: API provides a reference of itself

A caller SHALL be able to read the reference of the API as one Markdown document. The reference SHALL list every
operation a caller can run: the operations of the API itself, of an open file, of a series and of a script. It SHALL
list every type that an operation takes or returns. Reading the reference SHALL NOT need an open file and SHALL NOT
change anything in the app. The reference SHALL be the same text every time it is read in one version of the app.

#### Scenario: Reference is read without open files
- **WHEN** no file is open and a caller reads the reference
- **THEN** the reference is returned

#### Scenario: Every operation is listed
- **WHEN** a caller reads the reference
- **THEN** every operation it can call on the API, on a file, on a series and on a script is listed, the operations
  that hold files for a caller and that undo its changes included

#### Scenario: Types of operations are listed
- **WHEN** an operation takes a range of values and returns the statistics of a series
- **THEN** the reference lists the range type and the statistics type

#### Scenario: Reference is read twice
- **WHEN** a caller reads the reference twice
- **THEN** both texts are equal

### Requirement: Reference shows how every operation is called

The reference SHALL show, for every operation, its name, the names and types of its arguments in the order they are
passed, and the type of its result. An operation that is called with different sets of arguments SHALL be listed
under its name once for every set, the sets in the order of the number of their arguments. An argument that accepts no
value and a result that may be absent SHALL be shown as optional.

#### Scenario: Operation with two sets of arguments
- **WHEN** the statistics of a series are read for the whole series or for a range of values
- **THEN** the reference lists both ways to call the operation under its name, the one without arguments first

#### Scenario: Result that may be absent
- **WHEN** an operation returns the file selected in the app, and no file may be selected
- **THEN** the reference shows the result as optional

#### Scenario: Argument that accepts no value
- **WHEN** a series is created with a unit that may be left out
- **THEN** the reference shows the unit argument as optional and the name argument as not optional

#### Scenario: Operation without a result
- **WHEN** an operation returns nothing
- **THEN** the reference shows no result type for it

### Requirement: Operation is described in a fixed structure

The reference SHALL describe every operation in the same order of parts:

1. the way to call it;
2. one sentence that says what it does;
3. a longer description, when there is more to say;
4. the arguments that need a description, each with its name, its type and the description;
5. the result with its type and a description, when the result needs one.

An argument or a result whose name and type say everything SHALL be shown only in the way to call the operation. An
argument that accepts no value SHALL be described, and its description SHALL say what its absence means. An operation
that is called with different sets of arguments SHALL have a description for every set. The set that has the most
arguments SHALL hold the full description; a shorter set SHALL say in one sentence what the operation does without the
arguments it leaves out and SHALL refer to the full description instead of repeating it. The conditions an operation
fails for SHALL be part of its description.

#### Scenario: Operation with arguments, a result and failures
- **WHEN** an author reads the description of drawing the grid of a file
- **THEN** it holds, in this order, the way to call it, one sentence, a longer description that says what the
  operation fails for, the width and the bounds with their types and descriptions, and the returned image with its
  type and description

#### Scenario: Operation whose way of calling says everything
- **WHEN** an author reads the description of getting the path of a file
- **THEN** it holds the way to call it and one sentence, and no parts for arguments and the result

#### Scenario: Argument that needs no description
- **WHEN** an author reads the description of creating a series from a name, a unit and values
- **THEN** the unit and the values are described below the description and the name is shown only in the way to call
  the operation

#### Scenario: Argument that only one way of calling takes
- **WHEN** the values of a series are read for the whole series or for a range of values
- **THEN** the way of calling with the range describes the returned values, and the way of calling without it says
  that all values are read and refers to the way of calling with the range

#### Scenario: Argument that accepts no value
- **WHEN** an author reads the description of exporting the series of a file by their names
- **THEN** the description of the names says that every series is exported when no names are passed

### Requirement: Reference describes types and their fields

The reference SHALL describe every type in the same order of parts: its name; the way to create a value of it, for a
type that has fields; one sentence that says what it is; a longer description, when there is more to say; its fields,
each with its name, its type and a description, in the order they are passed when a value of the type is created; for
a type with a fixed set of values, every value with a description; its other operations, each with the way to call it
and a description. A field that may be absent SHALL be shown as optional. Every field and every value of a fixed set
SHALL have a description. Types SHALL be listed in the order of their names.

#### Scenario: Type that is passed as an argument
- **WHEN** a caller reads the reference to pass a range of values
- **THEN** the reference shows that a range is created from a start and an end, and that the end is exclusive

#### Scenario: Type with a fixed set of values
- **WHEN** a caller reads the reference to choose how decimated values are aggregated
- **THEN** the reference lists the mean, minimum, maximum and first value, each with a description

#### Scenario: Field whose name tells its meaning
- **WHEN** a caller reads the type of a position on the map
- **THEN** the latitude and the longitude are described, with their unit and direction

#### Scenario: Type with an operation of its own
- **WHEN** a caller reads the type of a range of values
- **THEN** the reference lists, after its fields, the operation that gives the number of values of the range

#### Scenario: Field with a unit
- **WHEN** a caller reads the type of the gridding parameters
- **THEN** the reference says that the cell size and the blanking distance are in meters

### Requirement: Operations are listed in the order of their names

The operations of the API, of a file, of a series and of a script SHALL be listed separately, in this order, and the
types after them. Each of these lists SHALL be one plain list in the order of the names of the operations, each
operation under its name.

#### Scenario: Operations of a file
- **WHEN** a caller reads the operations of a file
- **THEN** adding a mark comes before cropping to a polygon, and cropping before listing the lines

#### Scenario: Types after operations
- **WHEN** a caller reads the reference from its start
- **THEN** the operations of the API, of a file, of a series and of a script come first, and the types follow

### Requirement: Reference opens with the rules for Python code

The reference SHALL open with the description of the API itself. This description SHALL hold the rules that hold for
every operation when it is called by Python code that runs inside the app. They SHALL state:

- how the code gets the API, the parameters of a stored script and the file it was started on;
- how a result with fields is read and how a list result is used;
- which Python values are passed for a list, a map and a task;
- how a file, a series and a script are addressed, and that lines, ranges and mark indices read before a call that
  removes values or renumbers lines are read again after it;
- how a returned array becomes a numpy array, which arrays are accepted as arguments, and that an array of another
  element type is rejected;
- how an empty value is read and written, and that a text value of a file is only in an exported CSV;
- how a returned image becomes Python bytes;
- how a failed call is reported to the code: which exception the code catches for a wrong argument, for an index
  outside the data, for a file that cannot be read or written and for any other failure;
- which changes add undo frames in the app, and that a frame restores the values, the lines and the marks of a file;
- the one package that every type of the reference is imported from, and how a type is created;
- which operations work only on a GPR file, and which accept a GPR file but make no sense on it;
- how the code is run: the version of Python, when the packages it imports are installed, that nothing the code
  defines is kept for the next run, and how the code gets exclusive access to files;
- an example that reads a series, computes on it and writes a new series.

The opening rules SHALL NOT repeat what the description of an operation or of a type says.

#### Scenario: Code that needs the open files
- **WHEN** an author reads the reference to find the files to work on
- **THEN** the opening rules say where the code gets the API and the files

#### Scenario: Code that writes computed values
- **WHEN** an author reads the reference to write an array of 32-bit floats into a series
- **THEN** the opening rules say that values are passed as 64-bit floats and how to convert the array

#### Scenario: Code that handles a failed call
- **WHEN** an author reads the reference to handle a call with the name of a series that the file does not have
- **THEN** the opening rules say which exception the code catches for a wrong argument

#### Scenario: Code that changes a file several times
- **WHEN** an author reads the reference to learn how the user undoes the changes of the code
- **THEN** the opening rules say that every changing call adds its own undo frame and name the changes that add none

#### Scenario: Code that needs a package
- **WHEN** an author reads the reference to write code that imports a package
- **THEN** the opening rules say that no package comes with the app and that the package is installed before the
  first run

#### Scenario: Code that keeps a line after a crop
- **WHEN** an author reads the reference to work on the lines of a file after cropping it
- **THEN** the opening rules say that the lines and ranges read before the crop are stale

#### Scenario: Code that needs the positions of the traces
- **WHEN** an author reads the reference to read the latitude and the longitude of the traces of a GPR file
- **THEN** the description of listing the series of a file says which series a GPR file has

### Requirement: Description of an operation states its conditions and effects

The description of an operation SHALL state what the operation does and, where they apply: the units and the bounds of
its arguments and results, in their descriptions; the types of files it is rejected on and the other conditions it is
rejected for; its limits; what it does to data that already exists; and whether its change adds an undo frame, when
that differs from the general rule. A failure that holds for every operation of a file, of a series or of a script
SHALL be stated once, in the description of the file, the series or the script. A description SHALL NOT repeat what
the way of calling the operation already shows or what the description of a type it takes or returns says: an argument
or a result is described only when there is more to say than its name and type. A description SHALL NOT say how the
operation is implemented where a caller cannot observe it. A description SHALL name a thing by the name it has in the
way of calling the API (the schema of a script, the semantic of a series, a locked file, an attribute of a type) and
MAY explain that name once in plainer words.

#### Scenario: Reading the schema of a script
- **WHEN** an author reads the description of the operation that returns the schema of a script
- **THEN** it calls the result a schema, and "description" names only the field that says what the script does

#### Scenario: Importing a CSV
- **WHEN** an author reads the description of importing a CSV into a file
- **THEN** it says that the CSV has a header and one row per value of the file in file order, that columns are matched
  to series by header, that a matched series is overwritten even when it is read-only, and that an unknown header
  creates a series

#### Scenario: Applying a time lag
- **WHEN** an author reads the description of the series filter
- **THEN** it says which value of the source series the result holds at an index for a time lag of N, that every
  survey line is filtered independently, and that the result is a new series that is removed to reverse the filter

#### Scenario: Filtering a filtered series
- **WHEN** an author reads the description of the series filter to filter `TMI_LPF`
- **THEN** it says with the names of the series that the same filter starts from `TMI` again and replaces `TMI_LPF`,
  and that another filter is applied to `TMI_LPF` and gives a series named after it

#### Scenario: Series without a chart
- **WHEN** an author reads why filtering or selecting a series fails for a series without a chart
- **THEN** the description of selecting a series says which series have a chart

#### Scenario: Lines of a file as it is opened
- **WHEN** an author reads the description of listing the lines of a file
- **THEN** it says that the line indices are those the file holds and need not start at 0 or follow one another

#### Scenario: Task run as one undo frame
- **WHEN** an author reads the description of running a task as one undo frame
- **THEN** it says that the frame holds the file as it was before the task and is added when the task is done, above
  the frames that the calls of the task add

#### Scenario: File that is closed
- **WHEN** an author reads the description of an open file
- **THEN** it says once, for all its operations, that a call fails when the file is no longer open

#### Scenario: Building a grid
- **WHEN** an author reads the description of building a grid
- **THEN** it says that the grid replaces the grid of the file and that a grid above the size limit is rejected

#### Scenario: Drawing a grid that is just built
- **WHEN** an author reads the description of drawing the grid of a file
- **THEN** it says that the call fails while the grid is prepared for drawing after it is built

#### Scenario: Exchanging data as CSV
- **WHEN** an author reads the descriptions of exporting and importing a CSV
- **THEN** they say what separates the cells and how a number is written

#### Scenario: Operation whose run the user can cancel
- **WHEN** an author reads the description of running Python code that is not a stored script
- **THEN** it says that code that fails does not fail the operation and that the operation fails when the user
  cancels the run

#### Scenario: Result with a description of its own
- **WHEN** an author reads the description of an operation that returns the summary of a file
- **THEN** it does not list what the summary holds, which the description of the summary says

### Requirement: Reference describes stored scripts that run inside the app

The reference SHALL say what an embedded script gets when it is run: in the opening rules the API, its parameters
by name and the path of the open file of the run; in the description of a script parameter the Python type of the
value of each parameter type, what the script gets for a parameter without a value and for a parameter that names a
series by its semantic. The reference SHALL NOT describe how a script of the legacy format is run: neither its
command line, nor the copy of the file it works on, nor how it returns its result.

#### Scenario: Author writes a script to store
- **WHEN** an author reads the reference to write a script that marks anomalies of the file it is run on
- **THEN** the opening rules say how the script gets that file and its parameters, and the description of a script
  parameter says which Python value the script gets

#### Scenario: Script of the legacy format
- **WHEN** an author reads the reference to learn how a script that is not embedded is run
- **THEN** the reference names the legacy format and does not say how such a script is run

### Requirement: Description of a script says whether it runs inside the app

The description of a stored script SHALL say whether the script is embedded: run inside the app, where it works with
the open files through the API. A script SHALL be stored with the value its description has.

#### Scenario: Embedded script is read
- **WHEN** a caller reads the description of a stored script that runs inside the app
- **THEN** the description says that the script is embedded

#### Scenario: Author stores a script
- **WHEN** an author reads the description of storing a script
- **THEN** it says to set the script as embedded

#### Scenario: Script is stored as embedded
- **WHEN** a caller stores a script with a description that says it is embedded, and then runs it on an open file
- **THEN** the script runs inside the app

### Requirement: Script stored again gets the packages of its new code

Storing a script in place of a stored one SHALL drop the list of packages that was made for the code the script had,
so that the packages the new code imports are installed before its next run.

#### Scenario: Stored script gets another import
- **WHEN** a stored script that was run is stored again with code that imports a package the old code did not
  import, and is run
- **THEN** the package is installed before the run and the script runs

### Requirement: Python code is run without being stored

Running Python code SHALL run it inside the app as an embedded script that gets no parameters, and SHALL return after
the code has finished. The packages the code imports SHALL be installed before it runs. The result SHALL say whether
the code succeeded and SHALL hold the text the code printed, cut to its end when it is long, and the reason of a
failure. Code that fails SHALL NOT fail the operation, and the changes it made before it failed SHALL stay in the
files. The operation SHALL be rejected when the code is empty.

#### Scenario: Code succeeds
- **WHEN** a caller runs code that writes a series of an open file and prints `done`
- **THEN** the operation returns after the file shows the change, and the result says the code succeeded and holds
  `done`

#### Scenario: Code fails after a change
- **WHEN** a caller runs code that creates a series and then raises an exception
- **THEN** the operation does not fail: the result says the code failed and holds the reason, and the file has the
  series

#### Scenario: Empty code
- **WHEN** a caller runs empty code
- **THEN** the operation is rejected and nothing is run

## MODIFIED Requirements

### Requirement: Data changes can be undone in the app

A change of file data made through the API SHALL be added to the undo history of the app as one undo frame, so the
user can undo it in the app. This applies to setting series values, creating and removing a series, importing a CSV,
splitting, merging and removing lines, cropping to a polygon or to ranges, cropping GPR samples, removing the GPR
background and running a process script, for every file it changes. Running an embedded script or Python code SHALL
add no undo frame of its own: every changing call the code makes adds its frame. Applying a series filter, adding and
removing marks, building a grid and changing the display options of a grid SHALL NOT add an undo frame.

#### Scenario: User undoes a change made through the API
- **WHEN** a caller crops a file to ranges and the user then uses Undo in the app
- **THEN** the file has the values and lines it had before the crop

#### Scenario: Crop to ranges is one step
- **WHEN** a caller crops a file to five ranges and the user uses Undo once
- **THEN** the whole crop is undone

#### Scenario: Filter adds no undo step
- **WHEN** a caller removes a line, then applies a low-pass filter to a series, and the user uses Undo once
- **THEN** the frame that is undone is the removal of the line: the line is restored

### Requirement: Script run returns the outcome of the script

Running a script on open files SHALL return after the script has finished and its changes are loaded into the files.
The result SHALL say whether the script succeeded and SHALL hold the text the script printed, cut to its end when it
is long, and the reason of a failure. A script that fails SHALL NOT fail the operation. A run on several files SHALL
process them one after another and SHALL stop at the first file the script fails on. The operation SHALL be rejected
before the script starts when a required parameter has no value, a value is given for a hidden parameter, or the
script does not apply to the template of a file.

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
- **WHEN** a running embedded script runs another embedded script on an open file
- **THEN** the other script runs, and the calling script gets its result and goes on

### Requirement: Grid is built for one series of one file

Building a grid SHALL take a series, a cell size and a blanking distance, both positive, SHALL show the grid on the
map and SHALL return the series, the parameters, the width and height of the grid in cells and the part of the map
the grid covers. It SHALL be rejected when no grid can be built, because the series has no values or the data extent
is smaller than the cell size. The
display options of the grid of a series (the bounds of the color scale, analytic signal, hill shading, smoothing,
palette and color ramp) SHALL be read and changed without rebuilding the grid; before they are changed they SHALL
have the values saved for the series, with a color scale that spans the values of the series when no bounds are
saved. A color scale whose lower bound is above its upper bound SHALL be rejected.

#### Scenario: Grid built
- **WHEN** a caller builds a grid of `TMI` with a cell size of 1 m and a blanking distance of 5 m
- **THEN** the grid is shown on the map and the result has `TMI`, 1 m, 5 m, the grid size in cells and the corners
  of the part of the map the grid covers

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

### Requirement: Line edits are checked before they run

Splitting a line at a value index SHALL make that value the start of a new line, and SHALL be rejected when the index
is outside the file, is already the start of a line, or the file has no line column. Merging a line with the next
one SHALL be rejected for the last line of the file. Cropping to ranges SHALL keep the given ranges, each as one
line, and remove all other values; it SHALL be rejected when no ranges are given, a range is empty or outside the
file, the ranges are not in ascending order or overlap, or the file has no line column. Cropping to a polygon SHALL
keep the values inside the polygon and SHALL be rejected for fewer than three vertices. A rejected edit SHALL leave
the file unchanged.

#### Scenario: Line split
- **WHEN** line 0 of a file covers values 0 to 99 and a caller splits it at index 40
- **THEN** line 0 covers values 0 to 39 and the next line starts at index 40

#### Scenario: Split at a line start
- **WHEN** a line starts at index 100 and a caller splits at index 100
- **THEN** the operation is rejected and the lines are unchanged

#### Scenario: Split of a file without a line column
- **WHEN** a caller splits a line of a CSV file whose template has no line column
- **THEN** the operation is rejected, the file is unchanged and no undo frame is added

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
