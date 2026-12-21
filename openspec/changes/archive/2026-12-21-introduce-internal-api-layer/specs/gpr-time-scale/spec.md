## MODIFIED Requirements

### Requirement: GPR summary reports the sample time in nanoseconds

The `get_gpr_summary` MCP tool SHALL report the file's sample time in nanoseconds, with fractions kept, under the key
`sample_interval_nanos`, and SHALL NOT report the sample time under another key.

#### Scenario: DZT summary
- **WHEN** an agent calls `get_gpr_summary` for a DZT file with a range of 50 ns and 512 samples per scan
- **THEN** the result has `sample_interval_nanos` equal to 0.09765625 and no `sampleInterval` or
  `sampleIntervalNanos` key

#### Scenario: SEG-Y summary
- **WHEN** an agent calls `get_gpr_summary` for a SEG-Y file with a sample interval of 100 in its binary header
- **THEN** the result has `sample_interval_nanos` equal to 0.1
