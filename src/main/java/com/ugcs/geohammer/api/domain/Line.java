package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record Line(
        int index,
        ValueRange range
) {

    public Line {
        Check.notNull(range);
    }
}
