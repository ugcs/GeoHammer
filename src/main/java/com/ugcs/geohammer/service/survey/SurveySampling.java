package com.ugcs.geohammer.service.survey;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.OptionalDouble;

// Sampling of a survey in time
public record SurveySampling(Instant startTime, Instant endTime, int numSamples, int numPositions) {

    public SurveySampling {
        Check.notNull(startTime);
        Check.notNull(endTime);
        Check.condition(!endTime.isBefore(startTime));
        Check.condition(numSamples >= 0);
        Check.condition(numPositions >= 0);
    }

    public double durationSeconds() {
        return Duration.between(startTime, endTime).toMillis() / 1000.0;
    }

    @Nullable
    public Double sampleRate() {
		double duration = durationSeconds();
        return numSamples > 1 && duration > 0.0
                ? (numSamples - 1) / duration
                : null;
    }

    @Nullable
    public Double positionRate() {
        double duration = durationSeconds();
        return numPositions > 1 && duration > 0.0
                ? (numPositions - 1) / duration
                : null;
    }

    @Nullable
    public Double samplesPerPosition() {
        return numPositions > 0
                ? (double) numSamples / numPositions
                : null;
    }
}
