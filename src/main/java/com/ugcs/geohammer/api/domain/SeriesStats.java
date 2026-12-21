package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record SeriesStats(
        ValueRange range,
        int numNulls,
        // NaN when all the values are nulls
        double min,
        double max,
        double mean,
        double stddev,
        double median,
        // percentiles
        double percentile1,
        double percentile5,
        double percentile25,
        double percentile75,
        double percentile95,
        double percentile99
) {

	public SeriesStats {
		Check.notNull(range);
	}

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

	public boolean hasValues() {
		return range.size() > numNulls;
	}
}
