package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("Parameters of gridding.")
public record GridParams(
        @ApiDoc("Size of a grid cell in meters, above 0.")
        double cellSize,

        @ApiDoc("""
                Distance in meters, above 0: gaps between data up to twice this wide are filled, elsewhere the grid
                ends one cell from the data.""")
        double blankingDistance
) {

    public GridParams {
        Check.condition(cellSize > 0, "Cell size must be positive");
        Check.condition(blankingDistance > 0, "Blanking distance must be positive");
    }
}
