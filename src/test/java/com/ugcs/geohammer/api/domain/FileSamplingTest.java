package com.ugcs.geohammer.api.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FileSamplingTest {

    @Test
    void durationSeconds_endAfterStart_returnsSecondsWithMillis() {
        FileSampling sampling = new FileSampling(
                Instant.ofEpochMilli(100_000), Instant.ofEpochMilli(110_250), null, null, null);

        assertEquals(10.25, sampling.durationSeconds());
    }

    @Test
    void durationSeconds_endEqualToStart_returnsZero() {
        Instant time = Instant.ofEpochSecond(100);
        FileSampling sampling = new FileSampling(time, time, null, null, null);

        assertEquals(0.0, sampling.durationSeconds());
    }
}
