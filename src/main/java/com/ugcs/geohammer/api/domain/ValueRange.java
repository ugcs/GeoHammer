package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("""
        A range of value indices.

        A call that takes a range fails when the range is not inside the data.""")
public record ValueRange(
        @ApiDoc("Index of the first value, 0 or more.")
        int start,

        @ApiDoc("Index after the last value, not below `start`.")
        int end
) {

	public ValueRange {
		Check.condition(start >= 0 && end >= start,
				"Invalid range: [" + start + ", " + end + ")");
	}

	@ApiDoc("Number of values.")
	public int size() {
		return end - start;
	}
}
