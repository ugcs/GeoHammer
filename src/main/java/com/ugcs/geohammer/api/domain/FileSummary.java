package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

@ApiDoc("Summary of an open file.")
public record FileSummary(
        @ApiDoc("File name; `None` for a file that is not on disk.")
        @Nullable String name,

        @ApiDoc("Absolute path; `None` for a file that is not on disk.")
        @Nullable String path,

        @ApiDoc("Type of the file.")
        FileType type,

        @ApiDoc("""
                Name of the template of the file. A CSV file is read with a template, a description of a CSV format
                (separator, columns with their series names, units and semantics) chosen by the first lines of the
                file, such as `MagNIMBUS`: CSV files of one template name their series alike. Any other file gets
                the fixed name of its format: `sgy` or `dzt` for a GPR file, `SVLOG` for a sonar log, `nmea` for an
                NMEA log. `None` when the file has none.""")
        @Nullable String templateName,

        @ApiDoc("Number of values; of traces in a GPR file.")
        int numValues,

        @ApiDoc("Number of survey lines.")
        int numLines,

        @ApiDoc("Number of series.")
        int numSeries,

        @ApiDoc("Number that changes with every modification of the file and is never used again.")
        long version,

        @ApiDoc("Whether the file has changes that are not saved to disk.")
        boolean unsaved,

        @ApiDoc("Whether another caller has locked the file, see `withLock`.")
        boolean locked,

        @ApiDoc("Whether the file is selected in the app.")
        boolean selected
) {

    public FileSummary {
        Check.notNull(type);
    }
}
