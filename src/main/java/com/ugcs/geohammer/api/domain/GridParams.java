package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record GridParams(
        // meters
        double cellSize,
        double blankingDistance
) {

    public GridParams {
        Check.condition(cellSize > 0, "Cell size must be positive");
        Check.condition(blankingDistance > 0, "Blanking distance must be positive");
    }
}
