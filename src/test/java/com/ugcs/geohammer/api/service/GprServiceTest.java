package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.format.gpr.GprFile;
import com.ugcs.geohammer.format.gpr.Trace;
import com.ugcs.geohammer.model.LatLon;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GprServiceTest {

    private final GprService gprService = new GprService();

    @Test
    void getDecimatedSamples_wholeBuckets_returnsBucketMeans() {
        TraceFile file = createFile(
                new float[] {1, 2, 3, 4},
                new float[] {3, 4, 5, 6},
                new float[] {10, 20, 30, 40},
                new float[] {10, 20, 30, 40});

        double[][] rows = gprService.getDecimatedSamples(file, 2, 2,
                new ValueRange(0, 4), new ValueRange(0, 4));

        assertArrayEquals(new double[][] {{2.5, 4.5}, {15.0, 35.0}}, rows);
    }

    @Test
    void getDecimatedSamples_rangeNotMultipleOfBucket_lastBucketIsShorter() {
        TraceFile file = createFile(
                new float[] {1, 2, 3},
                new float[] {3, 4, 5},
                new float[] {5, 6, 7});

        double[][] rows = gprService.getDecimatedSamples(file, 2, 2,
                new ValueRange(0, 3), new ValueRange(0, 3));

        assertArrayEquals(new double[][] {{2.5, 4.0}, {5.5, 7.0}}, rows);
    }

    @Test
    void getDecimatedSamples_subRange_returnsSamplesOfTheRange() {
        TraceFile file = createFile(
                new float[] {0, 1, 2, 3},
                new float[] {10, 11, 12, 13},
                new float[] {20, 21, 22, 23},
                new float[] {30, 31, 32, 33});

        double[][] rows = gprService.getDecimatedSamples(file, 1, 1,
                new ValueRange(1, 3), new ValueRange(2, 4));

        assertArrayEquals(new double[][] {{12.0, 13.0}, {22.0, 23.0}}, rows);
    }

    @Test
    void getDecimatedSamples_emptyRange_returnsNoRows() {
        TraceFile file = createFile(new float[] {1, 2});

        double[][] rows = gprService.getDecimatedSamples(file, 1, 1,
                new ValueRange(1, 1), new ValueRange(0, 2));

        assertArrayEquals(new double[0][], rows);
    }

    @Test
    void getDecimatedSamples_shorterTrace_returnsNanForBucketWithoutSamples() {
        TraceFile file = createFile(
                new float[] {1, 2, 3, 4},
                new float[] {5, 6});

        double[][] rows = gprService.getDecimatedSamples(file, 1, 2,
                new ValueRange(0, 2), new ValueRange(0, 4));

        assertArrayEquals(new double[][] {{1.5, 3.5}, {5.5, Double.NaN}}, rows);
    }

    @Test
    void getDecimatedSamples_traceRangeOutsideFile_throws() {
        TraceFile file = createFile(new float[] {1, 2}, new float[] {3, 4});

        assertThrows(IndexOutOfBoundsException.class, () -> gprService.getDecimatedSamples(file, 1, 1,
                new ValueRange(1, 3), new ValueRange(0, 2)));
    }

    @Test
    void getDecimatedSamples_sampleRangeOutsideFile_throws() {
        TraceFile file = createFile(new float[] {1, 2}, new float[] {3, 4});

        assertThrows(IndexOutOfBoundsException.class, () -> gprService.getDecimatedSamples(file, 1, 1,
                new ValueRange(0, 2), new ValueRange(0, 3)));
    }

    @Test
    void getDecimatedSamples_nonPositiveBucketSize_throws() {
        TraceFile file = createFile(new float[] {1, 2}, new float[] {3, 4});
        ValueRange range = new ValueRange(0, 2);

        assertThrows(IllegalArgumentException.class,
                () -> gprService.getDecimatedSamples(file, 0, 1, range, range));
        assertThrows(IllegalArgumentException.class,
                () -> gprService.getDecimatedSamples(file, 1, 0, range, range));
    }

    private static TraceFile createFile(float[]... traceSamples) {
        List<Trace> traces = new ArrayList<>();
        for (float[] samples : traceSamples) {
            traces.add(new Trace(null, null, samples, new LatLon(0, 0), null));
        }
        return new TestGprFile(traces);
    }

    private static class TestGprFile extends GprFile {

        TestGprFile(List<Trace> traces) {
            setTraces(traces);
        }
    }
}
