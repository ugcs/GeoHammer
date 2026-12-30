package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

@ApiDoc("Summary of a series.")
public record SeriesSummary(
        @ApiDoc("Name of the series.")
        String name,

        @ApiDoc("One of `listSemantics()`; `None` for a series without one.")
        @Nullable String semantic,

        @ApiDoc("Unit of the values.")
        @Nullable String unit,

        @ApiDoc("What the series measures, when the template of the file says it.")
        @Nullable String description,

        @ApiDoc("Whether the series is shown in the chart.")
        boolean visible,

        @ApiDoc("""
                Whether `setValues` and `remove` fail for the series; only `importCsv` overwrites a read-only
                series. The format of the file decides it, as for the Line and Mark series; a created series is not
                read-only.""")
        boolean readOnly,

        @ApiDoc("Whether the series is selected in the chart of the file.")
        boolean selected
) {

    public SeriesSummary {
        Check.notNull(name);
    }
}
