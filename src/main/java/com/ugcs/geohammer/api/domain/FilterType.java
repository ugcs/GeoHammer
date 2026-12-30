package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

@ApiDoc("Filter of a series.")
public enum FilterType {
    @ApiDoc("Smooths the values with a low-pass filter.")
    LOW_PASS,
    @ApiDoc("Shifts the values along the line. A value that would come from outside the line is empty.")
    TIME_LAG,
    @ApiDoc("Subtracts from every value the median of the window around it.")
    RUNNING_MEDIAN
}
