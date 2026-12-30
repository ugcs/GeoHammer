package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import org.jspecify.annotations.Nullable;

@ApiDoc("""
        Sampling of a file in time.

        Positions usually come at a lower rate than values and are repeated in between.""")
public record FileSampling(
        @ApiDoc("""
                Time of the first value that has a time, in seconds since 1970-01-01 UTC:
                `datetime.fromtimestamp(sampling.startTime(), timezone.utc)` in Python.""")
        double startTime,

        @ApiDoc("Time of the last value that has a time, in seconds since 1970-01-01 UTC.")
        double endTime,

        @ApiDoc("Values per second; `None` when the file has one value or all values have the same time.")
        @Nullable Double sampleRate,

        @ApiDoc("""
                Position updates per second, where a position update is a value at a new position; `None` when the
                file has less than two of them or all values have the same time.""")
        @Nullable Double positionRate,

        @ApiDoc("Values per position update; `None` when the file has no positions.")
        @Nullable Double samplesPerPosition
) {

    private static final double MILLIS_PER_SECOND = 1000.0;

    @ApiDoc("Time from the start to the end, in seconds, rounded to a millisecond.")
    public double durationSeconds() {
        // the difference of two times since 1970 is not exact in a double
        return Math.round((endTime - startTime) * MILLIS_PER_SECOND) / MILLIS_PER_SECOND;
    }
}
