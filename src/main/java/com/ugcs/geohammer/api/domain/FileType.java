package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

@ApiDoc("""
        Type of an open file.

        There are two kinds of files. A data file (`CSV`, `SONAR`, `NMEA`) holds a sequence of values, one per
        measurement: every value has a number or a text in each series, a named column of the file. A GPR file holds
        a sequence of traces: a trace is a column of amplitude samples along the time and depth axis. Values and
        traces are addressed by their index, a position in file order counted from 0. A mark (a flag) annotates a
        notable value or trace, is shown on the chart and the map and is saved with the file.""")
public enum FileType {
    @ApiDoc("Ground penetrating radar file, SGY or DZT: traces of samples.")
    GPR,
    @ApiDoc("Text file of rows of values, read with a template.")
    CSV,
    @ApiDoc("SVLOG file of a sonar.")
    SONAR,
    @ApiDoc("NMEA log.")
    NMEA
}
