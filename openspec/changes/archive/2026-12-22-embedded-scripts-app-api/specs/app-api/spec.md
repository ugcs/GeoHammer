# Spec Delta

## MODIFIED Requirements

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
