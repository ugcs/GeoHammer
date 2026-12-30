package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("Summary of a built grid.")
public record GridSummary(
        @ApiDoc("Name of the series the grid is built from.")
        String seriesName,

        @ApiDoc("Parameters the grid is built with.")
        GridParams params,

        @ApiDoc("Number of columns of cells.")
        int width,

        @ApiDoc("Number of rows of cells.")
        int height,

        @ApiDoc("Part of the map the grid covers.")
        GeoBounds bounds
) {

    public GridSummary {
        Check.notNull(seriesName);
        Check.notNull(params);
        Check.notNull(bounds);
    }
}
