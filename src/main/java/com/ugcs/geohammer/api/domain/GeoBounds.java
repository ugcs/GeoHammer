package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record GeoBounds(GeoPoint min, GeoPoint max) {

	public GeoBounds {
		Check.notNull(min);
		Check.notNull(max);
	}
}
