package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record GridSummary(
        // series the grid is built from
        String seriesName,
        GridParams params,
        // cells
        int width,
        int height
) {

    public GridSummary {
        Check.notNull(seriesName);
        Check.notNull(params);
    }
}
