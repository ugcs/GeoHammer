package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("A rectangle on the map.")
public record GeoBounds(
		@ApiDoc("South-west corner.")
		GeoPoint min,

		@ApiDoc("North-east corner.")
		GeoPoint max
) {

	public GeoBounds {
		Check.notNull(min);
		Check.notNull(max);
	}
}
