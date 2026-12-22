package com.ugcs.geohammer.api.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class GridParamsTest {

    @Test
    void constructor_nonPositiveCellSize_throws() {
        assertThrows(IllegalArgumentException.class, () -> new GridParams(0, 2.0));
        assertThrows(IllegalArgumentException.class, () -> new GridParams(-0.5, 2.0));
    }

    @Test
    void constructor_nonPositiveBlankingDistance_throws() {
        assertThrows(IllegalArgumentException.class, () -> new GridParams(0.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new GridParams(0.5, -2.0));
    }

    @Test
    void constructor_notANumber_throws() {
        assertThrows(IllegalArgumentException.class, () -> new GridParams(Double.NaN, 2.0));
        assertThrows(IllegalArgumentException.class, () -> new GridParams(0.5, Double.NaN));
    }
}
