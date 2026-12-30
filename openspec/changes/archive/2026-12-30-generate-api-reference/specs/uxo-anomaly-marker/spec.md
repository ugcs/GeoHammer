## MODIFIED Requirements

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
