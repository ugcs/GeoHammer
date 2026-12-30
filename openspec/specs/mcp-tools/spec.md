# mcp-tools Specification

## Purpose

Defines how the operations of the app API are offered to AI agents as tools of the GeoHammer MCP server: how tools
are named, what they return, how much one call reads, and how calls of several agents and the user's own edits are
kept from overwriting each other. The rules of the operations themselves are defined by `app-api`.

## Requirements

### Requirement: Tool is named after the operation it runs

Each MCP tool SHALL run one operation of the app API and SHALL be named after it in snake_case, with the object of
the operation in the name where the operation belongs to a file or a series: `get_file_summary`,
`get_series_values`, `set_series_values`, `filter_series`, `build_grid`, `remove_line`. A tool that works on an open
file SHALL take it in the required argument `file`, which accepts the file name or the absolute path. A call that
names an unknown tool SHALL be answered with an error.

#### Scenario: File given by name
- **WHEN** `/data/survey.csv` is open and an agent calls `list_lines` with `file` = `survey.csv`
- **THEN** the lines of `/data/survey.csv` are returned

#### Scenario: File given by path
- **WHEN** an agent calls `list_lines` with `file` = `/data/survey.csv`
- **THEN** the same lines are returned

#### Scenario: File argument missing
- **WHEN** an agent calls `list_lines` without `file`
- **THEN** the call is answered with an error that names the missing argument

#### Scenario: Old tool name
- **WHEN** an agent calls `apply_filter`
- **THEN** the call is answered with an error that the tool is unknown

### Requirement: Changing tool returns the summary of what it changed

A tool that changes a file, a series or GPR samples SHALL return the summary of the changed object after the change,
the same summary the matching get tool returns: the file summary of `get_file_summary`, the series summary of
`get_series_summary`, the GPR summary of `get_gpr_summary`. A tool that returns other values next to a summary SHALL
put the summary under a key named after it (`file_summary`, `grid_summary`). A tool whose change does not show in a
summary SHALL return only the values that describe the change: `add_marks` returns `num_added` and `remove_marks`
returns `num_removed`. No tool SHALL answer a successful change with a text message alone.

#### Scenario: Line removed
- **WHEN** an agent calls `remove_line` on a file of 1000 values and 4 lines, removing a line of 200 values
- **THEN** the result is the file summary with `num_values` = 800 and `num_lines` = 3, as `get_file_summary` returns
  it afterwards

#### Scenario: Series created
- **WHEN** an agent calls `create_series` with `series` = `Residual`
- **THEN** the result is the summary of `Residual`, as `get_series_summary` returns it afterwards

#### Scenario: Script run
- **WHEN** an agent calls `run_script` and the script finishes
- **THEN** the result has `file_summary`, the summary of the file after the run, and `script_result`

#### Scenario: Marks added
- **WHEN** an agent calls `add_marks` with three indices, one of which already has a mark
- **THEN** the result is `num_added` = 2

### Requirement: Result keys are snake_case

The keys of tool results and the names of tool arguments SHALL be snake_case. A count SHALL be named `num_` followed
by what is counted. The semantic, the unit and the description of a series SHALL be left out of its summary when
they are not set. A range of values SHALL be returned as `start`, `end` (exclusive) and `count`. The file type SHALL
be one of `csv`, `sonar`, `nmea` and `gpr`.

#### Scenario: File summary keys
- **WHEN** an agent calls `get_file_summary`
- **THEN** the result has exactly the keys `name`, `path`, `type`, `template_name`, `num_values`, `num_lines`,
  `num_series`, `version`, `unsaved`, `locked` and `selected`

#### Scenario: Series without a unit
- **WHEN** an agent calls `get_series_summary` for a series that has no unit, semantic or description
- **THEN** the result has `name`, `visible`, `read_only` and `selected`, and no `unit`, `semantic` or `description`

#### Scenario: Line range
- **WHEN** an agent calls `list_lines` for a file whose first line covers values 0 to 249
- **THEN** the first line is returned with `index` = 0 and `range` of `start` = 0, `end` = 250 and `count` = 250

### Requirement: Failed call returns the reason

A tool call that fails SHALL be answered with a result marked as an error whose text is the reason of the failure, as
the rejected operation states it. A tool name in the text of an error or of a tool description SHALL be the name the
tool is listed under.

#### Scenario: File that is not open
- **WHEN** an agent calls `get_file_summary` with `file` = `other.csv`, which is not open
- **THEN** the result is marked as an error and its text names `other.csv` and lists the open files

#### Scenario: Missing grid
- **WHEN** an agent calls `get_grid_image` for a file that has no grid
- **THEN** the result is marked as an error and its text names the tool `build_grid`

### Requirement: Reads are limited and report what they covered

`get_series_values` SHALL return 1000 values by default and at most 10000 values in one call.
`get_decimated_series_values` and `get_decimated_gpr_samples` SHALL take a maximum number of buckets and choose the
bucket size so that the result does not exceed it. A read that asks for values beyond the end of the file SHALL be
cut at the end of the file and SHALL NOT fail. Every read SHALL return the range it covered, and a decimated read
the bucket size it used.

#### Scenario: Default page
- **WHEN** an agent calls `get_series_values` for a file of 50000 values without `start` and `count`
- **THEN** the values 0 to 999 are returned with `range` of `start` = 0, `end` = 1000 and `count` = 1000

#### Scenario: Page above the limit
- **WHEN** an agent calls `get_series_values` with `count` = 40000
- **THEN** 10000 values are returned and `range` has `count` = 10000

#### Scenario: Read past the end
- **WHEN** an agent calls `get_series_values` with `start` = 49900 and `count` = 500 for a file of 50000 values
- **THEN** 100 values are returned and `range` has `start` = 49900 and `end` = 50000

#### Scenario: Decimated read
- **WHEN** an agent calls `get_decimated_series_values` for a file of 50000 values with `num_buckets` = 100
- **THEN** 100 values per series are returned with `bucket_size` = 500

### Requirement: One call works on a file at a time

A tool call SHALL hold the file it names for the time of the call. A call on a file held by a call of another client
SHALL wait for the file, and SHALL be answered with an error that the file is busy when it is not free within 30
seconds. `locked` in the file summary SHALL be true while the file is held by a call of another client.

#### Scenario: Calls of two clients
- **WHEN** client A runs `import_csv` on a file and client B calls `set_series_values` on the same file meanwhile
- **THEN** B's call runs after A's import is complete

#### Scenario: Long script
- **WHEN** client A runs `run_script` on a file for several minutes and client B calls `remove_line` on the file
- **THEN** B's call is answered after 30 seconds with an error that the file is busy, and the line is not removed

#### Scenario: Busy file in the list
- **WHEN** client A runs `run_script` on a file and client B calls `list_files`
- **THEN** the file is listed with `locked` = true

### Requirement: Write to a file changed by somebody else is rejected

The server SHALL remember, for each client and file, the version of the file after the client's last call that named
it. A call of a tool that changes the file SHALL be rejected, and SHALL change nothing, when the version of the file
differs from the remembered one, with an error that tells the client to read the file again. A file the client has
not named in a call yet SHALL be changed without this check. The remembered version SHALL follow a file that is
saved under a new name and SHALL be dropped when the file is closed. Tools that only read a file, `build_grid` and
`set_grid_filter` SHALL NOT be checked.

#### Scenario: File edited in the app between calls
- **WHEN** an agent calls `list_lines` on a file, the user removes a line of the file in the app, and the agent calls
  `remove_line`
- **THEN** the call is rejected with an error that the file was modified and has to be read again, and no line is
  removed

#### Scenario: Read again
- **WHEN** the agent then calls `list_lines` and `remove_line` again
- **THEN** the line is removed

#### Scenario: Own changes in a row
- **WHEN** an agent calls `split_line` and then `remove_line` on a file nobody else changes
- **THEN** both calls succeed

#### Scenario: First call on a file
- **WHEN** an agent's first call that names a file is `add_marks`
- **THEN** the marks are added without a check

#### Scenario: File changed by another client
- **WHEN** client A calls `get_series_values` on a file, client B calls `set_series_values` on it, and A calls
  `set_series_values`
- **THEN** A's call is rejected and B's values stay

### Requirement: Client undoes only its own modifications

`undo` SHALL undo the client's own last modification when it is the newest step of the app's undo history, and SHALL
return the summaries of the files it restored. Repeated calls SHALL undo the client's earlier modifications, newest
first. When the undo history is empty or its newest step was made by another client or by the user in the app, on any
file, the call SHALL be answered with an error and nothing SHALL be undone. A client that reconnects SHALL NOT be
able to undo the modifications it made before.

#### Scenario: Own modification
- **WHEN** an agent calls `remove_line` on a file and then `undo`
- **THEN** the line is restored and the result lists the summary of the file with the `version` it had before
  `remove_line`

#### Scenario: Modifications newest first
- **WHEN** an agent calls `split_line`, then `remove_series`, then `undo` twice
- **THEN** the first `undo` restores the series and the second one undoes the split

#### Scenario: User edited after the agent
- **WHEN** an agent calls `remove_line` on file X, the user crops file Y in the app, and the agent calls `undo`
- **THEN** the call is answered with an error and both files stay as they are

#### Scenario: Undo after a filter
- **WHEN** an agent calls `remove_line`, then `filter_series`, then `undo`
- **THEN** the step that is undone is the removal of the line: the line is restored

#### Scenario: Nothing to undo
- **WHEN** an agent that has made no modifications calls `undo`
- **THEN** the call is answered with an error

### Requirement: Script tools work with scripts that run inside the app

`create_script` SHALL store an embedded script: one that runs inside the app and works with the open files through
the app API. Its description SHALL say what the code of such a script gets (the API, its parameters by name and the
path of the open file of the run) and SHALL refer to `get_api_reference` for the API. The descriptions of the script
tools SHALL NOT describe how a script of the legacy format is run as a separate process. `list_scripts` and
`get_script_code` SHALL say of every script whether it is embedded.

#### Scenario: Script created by an agent
- **WHEN** an agent calls `create_script` with code that reads its file through the app API, and then `run_script`
  with that script on an open file
- **THEN** the script runs inside the app, and `list_scripts` shows it with `embedded` = true

#### Scenario: Script of the legacy format is listed
- **WHEN** an agent calls `list_scripts` and a stored script is not embedded
- **THEN** the script is listed with `embedded` = false

### Requirement: Grid summary holds the extent of the grid

The summary of a grid that `build_grid` and `get_grid_image` return SHALL hold in `bounds` the part of the map the
grid covers, as `[south, west, north, east]` in degrees, the form that the `bounds` argument of `get_grid_image`
takes.

#### Scenario: Part of a built grid is drawn
- **WHEN** an agent calls `build_grid` and then `get_grid_image` with `bounds` set to the south-west quarter of the
  `bounds` that `build_grid` returned
- **THEN** the image shows that quarter of the grid
