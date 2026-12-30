package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

@ApiDoc("A position on the map.")
public record GeoPoint(
        @ApiDoc("Latitude in degrees, positive to the north.")
        double latitude,

        @ApiDoc("Longitude in degrees, positive to the east.")
        double longitude
) {
}
