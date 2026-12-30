package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

@ApiDoc("""
        How the values of a bucket become one value.

        Empty values and values that are not numbers are left out.""")
public enum Aggregation {
    @ApiDoc("Mean of the numbers.")
    MEAN,
    @ApiDoc("Smallest number.")
    MIN,
    @ApiDoc("Largest number.")
    MAX,
    @ApiDoc("First number.")
    FIRST
}
