package com.ugcs.geohammer.api.domain;

public record GprSummary(
        int numTraces,
        // samples per trace
        int numSamples,
        double sampleIntervalNanos,
        // distance between samples in air and in soil, meters
        double airSampleLength,
        double soilSampleLength,
        // samples per meter in air
        double airSampleDensity,
        boolean backgroundRemoved
) {
}
