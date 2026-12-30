package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("A survey line: consecutive values of a file.")
public record Line(
        @ApiDoc("Index of the line: the value that the Line series has at the values of the line.")
        int index,

        @ApiDoc("Value indices of the line.")
        ValueRange range
) {

    public Line {
        Check.notNull(range);
    }
}
