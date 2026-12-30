## ADDED Requirements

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
