# Spec Delta

## ADDED Requirements

### Requirement: Auto Time Lag Correction runs inside GeoHammer

The script SHALL run as an embedded script on the data already open in GeoHammer, on all rows of the file. It SHALL
take the series, latitude and longitude from the open file and the file lines from its line structure, SHALL NOT read
or write the file on disk, and SHALL NOT need packages other than numpy.

#### Scenario: Unsaved edits are used
- **WHEN** the user has cropped lines of a file without saving and runs Auto Time Lag Correction
- **THEN** the lag is estimated on the cropped data and the file on disk is unchanged

#### Scenario: Only numpy is installed
- **WHEN** the user runs Auto Time Lag Correction for the first time and numpy is not installed
- **THEN** only numpy is installed before the run

#### Scenario: Same estimate as before
- **WHEN** the script runs on a real survey file
- **THEN** the estimated shift, its uncertainty and the `<series>_LAG` values equal those of the process version on
  the same file

## MODIFIED Requirements

### Requirement: Lag-corrected series

The Auto Time Lag Correction script SHALL write the selected series shifted by the estimated number of measurements
to the column `<series>_LAG` with the unit of the series, with the same semantics as the time lag tool: the shift is
applied within each file line, and values shifted past a line end are left empty. When no reliable estimate is found,
the run SHALL fail with an error naming the reason, and the file SHALL NOT be changed.

#### Scenario: Estimate found
- **WHEN** the script estimates a shift of −22 measurements for series TMI in nT
- **THEN** the file gets column `TMI_LAG` in nT holding TMI shifted by −22 measurements within each file line

#### Scenario: No reliable estimate
- **WHEN** the script finds no reliable estimate
- **THEN** the run fails with an error dialog showing the reason, and the file is unchanged
