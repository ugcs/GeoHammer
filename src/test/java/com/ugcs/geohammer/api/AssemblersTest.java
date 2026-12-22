package com.ugcs.geohammer.api;

import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.api.domain.FileSummary;
import com.ugcs.geohammer.api.domain.FileType;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.api.domain.Line;
import com.ugcs.geohammer.api.domain.ScriptParameter;
import com.ugcs.geohammer.api.domain.ScriptResult;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import com.ugcs.geohammer.api.domain.SeriesSummary;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.dzt.DztFile;
import com.ugcs.geohammer.format.gpr.GprFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.format.svlog.SonarFile;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.model.IndexRange;
import com.ugcs.geohammer.model.LatLon;
import com.ugcs.geohammer.model.Range;
import com.ugcs.geohammer.service.gridding.GriddingFilter;
import com.ugcs.geohammer.service.gridding.GriddingParams;
import com.ugcs.geohammer.service.gridding.GriddingResult;
import com.ugcs.geohammer.service.palette.PaletteType;
import com.ugcs.geohammer.service.palette.SpectrumType;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.survey.SurveySampling;
import com.ugcs.geohammer.util.Result;
import jep.NDArray;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssemblersTest {

    private static final int LOCK_TIMEOUT_SECONDS = 5;

    @Test
    void toFileType_eachFileFormat_returnsItsType() {
        assertEquals(FileType.GPR, Assemblers.toFileType(new GprFile()));
        assertEquals(FileType.GPR, Assemblers.toFileType(new DztFile()));
        assertEquals(FileType.CSV, Assemblers.toFileType(new CsvFile(null)));
        assertEquals(FileType.SONAR, Assemblers.toFileType(new SonarFile()));
        assertEquals(FileType.NMEA, Assemblers.toFileType(new NmeaFile()));
    }

    @Test
    void toFileSummary_fileWithValues_returnsNamePathAndCounts() {
        ColumnSchema schema = new ColumnSchema();
        schema.addColumn(new Column("TMI"));
        schema.addColumn(new Column("Depth"));
        File source = new File("survey.csv");
        CsvFile file = new CsvFile(null);
        file.setFile(source);
        file.setGeoData(List.of(new GeoData(schema), new GeoData(schema), new GeoData(schema)));

        FileSummary summary = Assemblers.toFileSummary(file, false);

        assertEquals("survey.csv", summary.name());
        assertEquals(source.getAbsolutePath(), summary.path());
        assertEquals(FileType.CSV, summary.type());
        assertEquals(3, summary.numValues());
        assertEquals(2, summary.numSeries());
        assertEquals(file.getVersion(), summary.version());
        assertEquals(file.isUnsaved(), summary.unsaved());
    }

    @Test
    void toFileSummary_fileWithoutSource_hasNoNameAndPath() {
        FileSummary summary = Assemblers.toFileSummary(new CsvFile(null), false);

        assertNull(summary.name());
        assertNull(summary.path());
        assertEquals(0, summary.numValues());
        assertEquals(0, summary.numSeries());
    }

    @Test
    void toFileSummary_fileLockedByCaller_isNotLocked() throws Exception {
        CsvFile file = new CsvFile(null);

        FileSummary summary = file.withLock(() -> Assemblers.toFileSummary(file, false));

        assertFalse(summary.locked());
    }

    @Test
    void toFileSummary_fileLockedByAnotherThread_isLocked() throws Exception {
        CsvFile file = new CsvFile(null);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread thread = new Thread(() -> {
            try {
                file.withLock(() -> {
                    locked.countDown();
                    release.await();
                    return null;
                });
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        thread.start();
        try {
            assertTrue(locked.await(LOCK_TIMEOUT_SECONDS, TimeUnit.SECONDS));

            assertTrue(Assemblers.toFileSummary(file, false).locked());
        } finally {
            release.countDown();
            thread.join();
        }

        assertFalse(Assemblers.toFileSummary(file, false).locked());
    }

    @Test
    void toFileSampling_surveySampling_returnsItsTimeRangeAndRates() {
        Instant startTime = Instant.ofEpochSecond(100);
        Instant endTime = startTime.plusSeconds(2);
        SurveySampling sampling = new SurveySampling(startTime, endTime, 21, 5);

        FileSampling fileSampling = Assemblers.toFileSampling(sampling);

        assertEquals(new FileSampling(startTime, endTime, sampling.sampleRate(), sampling.positionRate(),
                sampling.samplesPerPosition()), fileSampling);
    }

    @Test
    void toLine_lineRange_returnsItsIndexAndRange() {
        assertEquals(new Line(3, new ValueRange(10, 25)), Assemblers.toLine(3, new IndexRange(10, 25)));
    }

    @Test
    void toSeriesSummary_column_returnsItsProperties() {
        Column column = new Column("TMI").withSemantic("TMI").withUnit("nT").withDisplay(true).withReadOnly(true);

        SeriesSummary summary = Assemblers.toSeriesSummary(new CsvFile(null), column, false);

        assertEquals(new SeriesSummary("TMI", "TMI", "nT", null, true, true, false), summary);
    }

    @Test
    void toSeriesSummary_emptySemanticAndUnit_returnsNulls() {
        Column column = new Column("Depth").withSemantic("").withUnit("").withDisplay(false).withReadOnly(false);

        SeriesSummary summary = Assemblers.toSeriesSummary(new CsvFile(null), column, false);

        assertEquals(new SeriesSummary("Depth", null, null, null, false, false, false), summary);
    }

    @Test
    void toFileSummary_selectedFile_isSelected() {
        CsvFile file = new CsvFile(null);

        assertTrue(Assemblers.toFileSummary(file, true).selected());
        assertFalse(Assemblers.toFileSummary(file, false).selected());
    }

    @Test
    void toSeriesSummary_selectedSeries_isSelected() {
        CsvFile file = new CsvFile(null);
        Column column = new Column("TMI");

        assertTrue(Assemblers.toSeriesSummary(file, column, true).selected());
        assertFalse(Assemblers.toSeriesSummary(file, column, false).selected());
    }

    @Test
    void toGridSummary_gridOfThreeByTwoCells_returnsParamsAndSize() {
        GriddingResult result = new GriddingResult("TMI", new float[3][2],
                new LatLon(0, 0), new LatLon(1, 1), new GriddingParams(0.5, 2.0), false);

        GridSummary summary = Assemblers.toGridSummary(result);

        assertEquals(new GridSummary("TMI", new GridParams(0.5, 2.0), 3, 2), summary);
    }

    @Test
    void toGridSummary_emptyGrid_returnsZeroSize() {
        GriddingResult result = new GriddingResult("TMI", new float[0][],
                new LatLon(0, 0), new LatLon(1, 1), new GriddingParams(0.5, 2.0), false);

        GridSummary summary = Assemblers.toGridSummary(result);

        assertEquals(0, summary.width());
        assertEquals(0, summary.height());
    }

    @Test
    void toGridFilter_filter_returnsOptionsWithLowerCaseNames() {
        GriddingFilter filter = new GriddingFilter(new Range(-1.5, 2.5), true, false, true,
                PaletteType.HISTOGRAM, SpectrumType.VIVID_RAINBOW);

        GridFilter gridFilter = Assemblers.toGridFilter(filter);

        assertEquals(new GridFilter(-1.5, 2.5, true, false, true, "histogram", "vivid_rainbow"), gridFilter);
    }

    @Test
    void toGriddingFilter_eachPaletteAndSpectrum_roundTrips() {
        for (PaletteType paletteType : PaletteType.values()) {
            for (SpectrumType spectrumType : SpectrumType.values()) {
                GriddingFilter filter = new GriddingFilter(new Range(-1.5, 2.5), true, false, true,
                        paletteType, spectrumType);

                GridFilter gridFilter = Assemblers.toGridFilter(filter);

                assertEquals(filter, Assemblers.toGriddingFilter(gridFilter));
            }
        }
    }

    @Test
    void toGriddingFilter_unknownPalette_throwsWithPalettes() {
        GridFilter gridFilter = new GridFilter(0, 1, false, false, false, "Linear", "viridis");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Assemblers.toGriddingFilter(gridFilter));

        assertEquals("Unknown palette: Linear; palettes: linear, gaussian, histogram", e.getMessage());
    }

    @Test
    void toGriddingFilter_unknownSpectrum_throws() {
        GridFilter gridFilter = new GridFilter(0, 1, false, false, false, "linear", "plasma");

        assertThrows(IllegalArgumentException.class, () -> Assemblers.toGriddingFilter(gridFilter));
    }

    @Test
    void toScriptSchema_script_returnsItsParameters() {
        com.ugcs.geohammer.service.script.model.ScriptParameter window =
                new com.ugcs.geohammer.service.script.model.ScriptParameter(
                "window", "Window", com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType.INTEGER,
                "10", true, null, 1.0, 100.0, null, null);
        ScriptMetadata metadata = new ScriptMetadata("smooth.py", "Smooth", List.of(window), List.of("csv"),
                List.of("win"), false);

        ScriptSchema schema = Assemblers.toScriptSchema(metadata);

        assertEquals(new ScriptSchema("smooth.py", "Smooth", List.of("csv"), List.of("win"), List.of(
                new ScriptParameter("window", "Window", "INTEGER", true, "10", null, 1.0, 100.0, true, null))),
                schema);
    }

    @Test
    void fromScriptSchema_schema_returnsItsMetadata() {
        ScriptSchema schema = new ScriptSchema("smooth.py", "Smooth", List.of("MagNIMBUS"), List.of("win"),
                List.of(new ScriptParameter("window", "Window", "integer", true, "10", null, 1.0, 100.0,
                        null, null)));

        ScriptMetadata metadata = Assemblers.fromScriptSchema(schema);

        assertEquals(new ScriptMetadata("smooth.py", "Smooth", List.of(
                new com.ugcs.geohammer.service.script.model.ScriptParameter(
                        "window", "Window", com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType.INTEGER,
                        "10", true, null, 1.0, 100.0, null, null)),
                List.of("MagNIMBUS"), List.of("win"), false), metadata);
    }

    @Test
    void fromScriptSchema_nameOnly_setsExtensionDisplayNameAndCsvTemplate() {
        ScriptSchema schema = new ScriptSchema("smooth", null, List.of(" "), null, List.of());

        ScriptMetadata metadata = Assemblers.fromScriptSchema(schema);

        assertEquals(new ScriptMetadata("smooth.py", "smooth", List.of(), List.of("csv"), null, false), metadata);
    }

    @Test
    void fromScriptParameter_unknownType_throws() {
        ScriptParameter parameter = new ScriptParameter("window", null, "number", false, null,
                null, null, null, null, null);

        assertThrows(IllegalArgumentException.class, () -> Assemblers.fromScriptParameter(parameter));
    }

    @Test
    void toScriptParameter_semanticColumnWithoutDefault_isHiddenAndHasNoDefaultValue() {
        com.ugcs.geohammer.service.script.model.ScriptParameter column =
                new com.ugcs.geohammer.service.script.model.ScriptParameter(
                "latitude-column", null, com.ugcs.geohammer.service.script.model.ScriptParameter.ParameterType.COLUMN_NAME,
                null, false, null, null, null, null, "Latitude");

        ScriptParameter parameter = Assemblers.toScriptParameter(column);

        assertEquals(new ScriptParameter("latitude-column", "latitude-column", "COLUMN_NAME", false, null,
                null, null, null, false, "Latitude"), parameter);
    }

    @Test
    void toPaletteNames_paletteTypes_returnsLowerCaseNames() {
        assertEquals(List.of("linear", "gaussian", "histogram"), Assemblers.toPaletteNames(PaletteType.values()));
    }

    @Test
    void toScriptResult_succeededRun_hasOutputAndNoError() {
        ScriptResult result = Assemblers.toScriptResult(new Result<>("done", null));

        assertEquals(new ScriptResult(true, "done", null), result);
    }

    @Test
    void toScriptResult_failedRun_hasOutputAndErrorMessage() {
        ScriptResult result = Assemblers.toScriptResult(
                new Result<>("partial", new IllegalStateException("Process failed with exit code 3")));

        assertEquals(new ScriptResult(false, "partial", "Process failed with exit code 3"), result);
    }

    @Test
    void toScriptResult_errorWithoutMessage_hasErrorName() {
        ScriptResult result = Assemblers.toScriptResult(new Result<>(null, new CancellationException()));

        assertEquals(new ScriptResult(false, null, "java.util.concurrent.CancellationException"), result);
    }

    @Test
    void toNumbers_nan_returnsNull() {
        assertEquals(Arrays.asList(1.5, null), Assemblers.toNumbers(new NDArray<>(new double[]{1.5, Double.NaN})));
        assertEquals(List.of(1.0, 0.0), Assemblers.toNumbers(new NDArray<>(new byte[]{1, 0})));
    }

    @Test
    void toNumbers_unsignedArray_returnsUnsignedValues() {
        assertEquals(List.of(1.0, 200.0), Assemblers.toNumbers(new NDArray<>(new byte[]{1, (byte) 200}, true)));
        assertEquals(List.of(40000.0), Assemblers.toNumbers(new NDArray<>(new short[]{(short) 40000}, true)));
        assertEquals(List.of(4e9), Assemblers.toNumbers(new NDArray<>(new int[]{(int) 4_000_000_000L}, true)));
        assertEquals(List.of(0x1p64), Assemblers.toNumbers(new NDArray<>(new long[]{-1}, true)));
    }

    @Test
    void toNumbers_booleanArray_returnsOnesAndZeros() {
        assertEquals(List.of(1.0, 0.0), Assemblers.toNumbers(new NDArray<>(new boolean[]{true, false})));
    }

    @Test
    void toNumberArray_emptyAndTextValues_returnsNan() {
        assertArrayEquals(new double[]{7, Double.NaN, Double.NaN},
                Assemblers.toNumberArray(Arrays.asList(7, null, "text")).getData());
    }

    @Test
    void toIndices_longArray_returnsIntegers() {
        assertEquals(List.of(5, 20), Assemblers.toIndices(new NDArray<>(new long[]{5, 20})));
        assertEquals(List.of(40000), Assemblers.toIndices(new NDArray<>(new short[]{(short) 40000}, true)));
        assertThrows(IllegalArgumentException.class,
                () -> Assemblers.toIndices(new NDArray<>(new long[]{1, 2, 3, 4}, 2, 2)));
    }
}
