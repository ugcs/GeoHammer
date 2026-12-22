package com.ugcs.geohammer.api.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValueRangeTest {

    @Test
    void size_rangeWithValues_excludesEnd() {
        assertEquals(5, new ValueRange(10, 15).size());
    }

    @Test
    void size_emptyRange_returnsZero() {
        assertEquals(0, new ValueRange(7, 7).size());
    }

    @Test
    void constructor_negativeStart_throws() {
        assertThrows(IllegalArgumentException.class, () -> new ValueRange(-1, 5));
    }

    @Test
    void constructor_endBeforeStart_throws() {
        assertThrows(IllegalArgumentException.class, () -> new ValueRange(5, 2));
    }
}
