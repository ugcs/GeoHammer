## MODIFIED Requirements

### Requirement: Event regardless of entry point
The system SHALL send the filter application event both when the filter is started from the tool panel and when it
is started through the MCP server, with the same properties.

#### Scenario: Filter applied through MCP
- **WHEN** an MCP client runs `filter_series` with `running_median` on a data file
- **THEN** the system sends `geohammer-filter-applied` with `filter` = `running_median` and the file template

#### Scenario: Background removal through MCP
- **WHEN** an MCP client runs `remove_gpr_background` on a GPR file whose background is not removed
- **THEN** the system sends `geohammer-filter-applied` with `filter` = `background_removal`
