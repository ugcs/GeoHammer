package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record ValueRange(
        int start,
        // exclusive
        int end
) {

	public ValueRange {
		Check.condition(start >= 0 && end >= start,
				"Invalid range: [" + start + ", " + end + ")");
	}

	public int size() {
		return end - start;
	}
}
