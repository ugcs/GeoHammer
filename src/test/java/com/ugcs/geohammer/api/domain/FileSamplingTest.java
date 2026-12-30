package com.ugcs.geohammer.api.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FileSamplingTest {

    @Test
    void durationSeconds_endAfterStart_returnsSecondsWithMillis() {
        FileSampling sampling = new FileSampling(100.0, 110.25, null, null, null);

        assertEquals(10.25, sampling.durationSeconds());
    }

    @Test
    void durationSeconds_timesOfThisCentury_returnsSecondsRoundedToMillis() {
        FileSampling sampling = new FileSampling(1_767_000_000.123, 1_767_000_010.373, null, null, null);

        assertEquals(10.25, sampling.durationSeconds());
    }

    @Test
    void durationSeconds_endEqualToStart_returnsZero() {
        FileSampling sampling = new FileSampling(100.0, 100.0, null, null, null);

        assertEquals(0.0, sampling.durationSeconds());
    }
}
