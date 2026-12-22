package com.ugcs.geohammer.service.survey;

import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.Semantic;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SurveyServiceTest {

    private static final long START_TIME = 1_700_000_000_000L;

    private static final double TOLERANCE = 1e-9;

    private final SurveyService surveyService = new SurveyService();

    private final ColumnSchema schema = createSchema();

    @Test
    void getSampling_samplesWithTime_returnsTimeRangeAndRates() {
        // 10 Hz samples over 2 seconds, position changes every 5 samples
        List<GeoData> values = new ArrayList<>();
        for (int i = 0; i <= 20; i++) {
            values.add(createValue(START_TIME + 100L * i, 56.0 + (i / 5) * 1e-5, 24.0));
        }

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(Instant.ofEpochMilli(START_TIME), sampling.startTime());
        assertEquals(Instant.ofEpochMilli(START_TIME + 2000), sampling.endTime());
        assertEquals(21, sampling.numSamples());
        assertEquals(5, sampling.numPositions());
        assertEquals(2.0, sampling.durationSeconds(), TOLERANCE);
        assertEquals(10.0, sampling.sampleRate(), TOLERANCE);
        assertEquals(2.0, sampling.positionRate(), TOLERANCE);
        assertEquals(4.2, sampling.samplesPerPosition(), TOLERANCE);
    }

    @Test
    void getSampling_noFile_returnsNull() {
        assertNull(surveyService.getSampling(null));
    }

    @Test
    void getSampling_noSamples_returnsNull() {
        assertNull(surveyService.getSampling(createFile(List.of())));
    }

    @Test
    void getSampling_samplesWithoutTime_returnsNull() {
        List<GeoData> values = List.of(
                createValue(null, 56.0, 24.0),
                createValue(null, 56.1, 24.0));

        assertNull(surveyService.getSampling(createFile(values)));
    }

    @Test
    void getSampling_samplesAtOneTime_hasNoRates() {
        List<GeoData> values = List.of(
                createValue(START_TIME, 56.0, 24.0),
                createValue(START_TIME, 56.1, 24.0));

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(sampling.startTime(), sampling.endTime());
        assertEquals(0.0, sampling.durationSeconds());
        assertNull(sampling.sampleRate());
        assertNull(sampling.positionRate());
        assertEquals(1.0, sampling.samplesPerPosition(), TOLERANCE);
    }

    @Test
    void getSampling_samplesWithoutTimeInside_countsAllSamples() {
        List<GeoData> values = List.of(
                createValue(START_TIME, 56.0, 24.0),
                createValue(null, 56.0, 24.0),
                createValue(START_TIME + 1000, 56.0, 24.0));

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(3, sampling.numSamples());
        assertEquals(2.0, sampling.sampleRate(), TOLERANCE);
    }

    @Test
    void getSampling_onePosition_hasNoPositionRate() {
        List<GeoData> values = List.of(
                createValue(START_TIME, 56.0, 24.0),
                createValue(START_TIME + 1000, 56.0, 24.0));

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(1, sampling.numPositions());
        assertNull(sampling.positionRate());
        assertEquals(2.0, sampling.samplesPerPosition(), TOLERANCE);
    }

    @Test
    void getSampling_samplesWithoutPosition_areNotCountedAsPositions() {
        List<GeoData> values = List.of(
                createValue(START_TIME, null, null),
                createValue(START_TIME + 500, null, null));

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(0, sampling.numPositions());
        assertNull(sampling.positionRate());
        assertNull(sampling.samplesPerPosition());
    }

    @Test
    void getSampling_repeatedPosition_isCountedOnce() {
        List<GeoData> values = List.of(
                createValue(START_TIME, 56.0, 24.0),
                createValue(START_TIME + 500, null, null),
                createValue(START_TIME + 1000, 56.0, 24.0),
                createValue(START_TIME + 1500, 56.1, 24.0));

        SurveySampling sampling = surveyService.getSampling(createFile(values));

        assertNotNull(sampling);
        assertEquals(2, sampling.numPositions());
    }

    private static ColumnSchema createSchema() {
        ColumnSchema schema = new ColumnSchema();
        schema.addColumn(new Column("lat").withSemantic(Semantic.LATITUDE.getName()));
        schema.addColumn(new Column("lon").withSemantic(Semantic.LONGITUDE.getName()));
        return schema;
    }

    private GeoData createValue(Long timestamp, Double latitude, Double longitude) {
        GeoData value = new GeoData(schema);
        value.setTimestamp(timestamp);
        value.setLatitude(latitude);
        value.setLongitude(longitude);
        return value;
    }

    private static CsvFile createFile(List<GeoData> values) {
        CsvFile file = new CsvFile(null);
        file.setGeoData(values);
        return file;
    }
}
