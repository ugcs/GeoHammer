# Spec Delta

## MODIFIED Requirements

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
the range of rows of that line. The script itself limits its work to that range. A run with a line the file does not
have SHALL fail before the script starts.

#### Scenario: Script on one line
- **WHEN** an embedded script with a line parameter runs on line 2 of a file with three lines, and reads and
  writes a column in the range of that line
- **THEN** it gets the values of line 2 only, and the column values of lines 1 and 3 are unchanged

## RENAMED Requirements

- FROM: `### Requirement: Line parameter limits embedded scripts to one line`
- TO: `### Requirement: Embedded scripts get the selected line`

## REMOVED Requirements

### Requirement: Embedded scripts remove rows on CSV and NMEA files

**Reason**: Embedded scripts use the app API, which removes lines and crops to ranges; no built-in script removes chosen
rows.
**Migration**: Remove lines or crop the file to ranges.

### Requirement: Embedded scripts save chosen rows of CSV files

**Reason**: Embedded scripts use the app API, which exports series of the whole file; no built-in script saves chosen
rows.
**Migration**: Export the series to a CSV, or write the chosen values from the script.
