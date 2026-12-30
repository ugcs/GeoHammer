package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("""
        Statistics of the values of a range.

        Computed over the numbers of the range: every statistic is NaN when the range has no numbers.""")
public record SeriesStats(
        @ApiDoc("Values the statistics are of.")
        ValueRange range,

        @ApiDoc("Number of values that are empty or not numbers.")
        int numNulls,

        @ApiDoc("Smallest number.")
        double min,

        @ApiDoc("Largest number.")
        double max,

        @ApiDoc("Mean.")
        double mean,

        @ApiDoc("Standard deviation.")
        double stddev,

        @ApiDoc("Median.")
        double median,

        @ApiDoc("1st percentile.")
        double percentile1,

        @ApiDoc("5th percentile.")
        double percentile5,

        @ApiDoc("25th percentile.")
        double percentile25,

        @ApiDoc("75th percentile.")
        double percentile75,

        @ApiDoc("95th percentile.")
        double percentile95,

        @ApiDoc("99th percentile.")
        double percentile99
) {

	public SeriesStats {
		Check.notNull(range);
	}

	@ApiDoc("Statistics of a range without numbers.")
	public static SeriesStats ofNulls(ValueRange range) {
		return new SeriesStats(
				range,
				range.size(),
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN,
				Double.NaN
		);
	}

	@ApiDoc("Whether the range has numbers.")
	public boolean hasValues() {
		return range.size() > numNulls;
	}
}
