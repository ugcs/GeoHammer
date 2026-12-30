# uxo-anomaly-marker Specification

## Purpose

Finds magnetic anomalies that may be unexploded ordnance in a data file and marks one row per anomaly, so that users
can review candidate targets on the chart and the map.

## Requirements

### Requirement: UXO Anomaly Marker runs inside GeoHammer

The built-in script "UXO Anomaly Marker" SHALL run as an embedded script on the data already open in GeoHammer, on
all rows of the file. It SHALL read the analysed column and the latitude and longitude columns from the open file,
SHALL NOT read or write the file on disk, and SHALL process files whose header is not on the first line.

#### Scenario: File with comment lines before the header
- **WHEN** the user runs UXO Anomaly Marker on an open MagDrone file that starts with `%` comment lines
- **THEN** the script finds and marks anomalies instead of failing with a header error

#### Scenario: Unsaved edits are used
- **WHEN** the user has unsaved changes in the analysed column and runs UXO Anomaly Marker
- **THEN** anomalies are searched in the edited values, and the file on disk is unchanged

### Requirement: UXO anomalies are found by deviation from the running median

A row SHALL be an anomaly candidate when its value is a local maximum or minimum with a prominence above the
threshold and its value differs from the running median over the window (centered, shorter at the file ends) by more
than the threshold. The results SHALL be the same as those of the process version of the script on the same data.

#### Scenario: Same result as before
- **WHEN** UXO Anomaly Marker runs on a MagNIMBUS file with the default parameters
- **THEN** the marked rows and amplitudes equal those of the process version of the script on the same file

### Requirement: Close UXO candidates form one anomaly

Candidates closer to each other than the minimum distance, directly or through other candidates, SHALL form one
anomaly, represented by its candidate with the largest absolute deviation. Candidates without valid coordinates SHALL
be dropped.

#### Scenario: Two peaks of one anomaly
- **WHEN** two candidates 1 m apart are found with minimum distance 2 m and deviations 8 nT and -12 nT
- **THEN** one anomaly is marked, at the row with -12 nT

### Requirement: UXO Anomaly Marker writes amplitudes

After a successful run the file SHALL have the column `Marked_Anomaly_Amplitude` holding the signed deviation from the
running median at each anomaly row and empty values elsewhere. A run SHALL add two undo frames, one for each of the
two columns it writes: the first Undo SHALL restore the `Auto-Marked` column and the marks, the second the
`Marked_Anomaly_Amplitude` column.

#### Scenario: Amplitude at the anomaly row
- **WHEN** the script finds one anomaly at row 40 deviating by -12 nT
- **THEN** `Marked_Anomaly_Amplitude` is -12 at row 40 and empty in all other rows

#### Scenario: Undo after a run
- **WHEN** the script marks rows 40 and 90 of a file that has neither of the two columns, and the user presses Undo
  twice
- **THEN** after the first Undo rows 40 and 90 are not marked and the file has no `Auto-Marked` column, and after the
  second it has no `Marked_Anomaly_Amplitude` column

### Requirement: UXO Anomaly Marker marks anomalies

With "Override existing marks" off, the anomaly rows SHALL be marked in addition to the existing marks; with it on,
the marks SHALL be exactly the anomaly rows. The `Auto-Marked` column SHALL toggle for every row whose marked state
the run changed, keeping its previous values elsewhere (0 when the column did not exist).

#### Scenario: Marks kept
- **WHEN** row 3 is marked and the script finds anomalies at rows 40 and 90 with "Override existing marks" off
- **THEN** rows 3, 40 and 90 are marked, and `Auto-Marked` is 1 at rows 40 and 90 and 0 at row 3

#### Scenario: Marks overridden
- **WHEN** row 3 is marked and the script finds anomalies at rows 40 and 90 with "Override existing marks" on
- **THEN** only rows 40 and 90 are marked

#### Scenario: No anomalies
- **WHEN** no value deviates from the running median by more than the threshold
- **THEN** the status bar reports 0 anomalies, `Marked_Anomaly_Amplitude` has only empty values and the marks are
  unchanged unless "Override existing marks" is on
