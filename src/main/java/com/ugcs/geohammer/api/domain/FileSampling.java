package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;

public record FileSampling(
        Instant startTime,
        Instant endTime,
        @Nullable Double sampleRate,
        @Nullable Double positionRate,
        @Nullable Double samplesPerPosition
) {

    public FileSampling {
        Check.notNull(startTime);
        Check.notNull(endTime);
    }

    public double durationSeconds() {
        return Duration.between(startTime, endTime).toMillis() / 1000.0;
    }
}
