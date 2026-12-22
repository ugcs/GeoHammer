package com.ugcs.geohammer.api.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeriesStatsTest {

    @Test
    void ofNulls_range_countsEveryValueAsNull() {
        ValueRange range = new ValueRange(10, 15);

        SeriesStats stats = SeriesStats.ofNulls(range);

        assertEquals(range, stats.range());
        assertEquals(5, stats.numNulls());
        assertTrue(Double.isNaN(stats.min()));
        assertTrue(Double.isNaN(stats.mean()));
        assertTrue(Double.isNaN(stats.percentile99()));
        assertFalse(stats.hasValues());
    }

    @Test
    void hasValues_fewerNullsThanValues_returnsTrue() {
        SeriesStats stats = new SeriesStats(new ValueRange(0, 5), 4, 1, 1, 1, 0, 1, 1, 1, 1, 1, 1, 1);

        assertTrue(stats.hasValues());
    }

    @Test
    void hasValues_emptyRange_returnsFalse() {
        assertFalse(SeriesStats.ofNulls(new ValueRange(3, 3)).hasValues());
    }
}
