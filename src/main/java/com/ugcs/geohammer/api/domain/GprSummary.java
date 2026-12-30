package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

@ApiDoc("Summary of a GPR file.")
public record GprSummary(
        @ApiDoc("Number of traces.")
        int numTraces,

        @ApiDoc("Number of samples in a trace.")
        int numSamples,

        @ApiDoc("Time between samples, in nanoseconds.")
        double sampleIntervalNanos,

        @ApiDoc("Distance between samples in air, in meters.")
        double airSampleLength,

        @ApiDoc("Distance between samples in soil, in meters.")
        double soilSampleLength,

        @ApiDoc("Samples per meter in air.")
        double airSampleDensity,

        @ApiDoc("Whether the average trace is subtracted, see `removeGprBackground`.")
        boolean backgroundRemoved
) {
}
