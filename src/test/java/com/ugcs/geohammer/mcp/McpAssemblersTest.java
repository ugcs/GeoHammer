package com.ugcs.geohammer.mcp;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.domain.FileSampling;
import com.ugcs.geohammer.api.domain.GeoBounds;
import com.ugcs.geohammer.api.domain.GeoPoint;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import com.ugcs.geohammer.api.domain.ScriptSchema;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McpAssemblersTest {

    private static final GridFilter DEFAULT_FILTER
            = new GridFilter(-1.5, 2.5, true, false, true, "histogram", "vivid_rainbow");

    @Test
    void gridSummary_grid_hasSeriesParamsSizeAndBounds() {
        GridSummary grid = new GridSummary("TMI", new GridParams(0.5, 2.0), 30, 20,
                new GeoBounds(new GeoPoint(56.5, 24.25), new GeoPoint(57, 25)));

        ObjectNode node = McpAssemblers.gridSummary(grid);

        assertEquals("TMI", node.get("series_name").asText());
        assertEquals(0.5, node.get("grid_params").get("cell_size").asDouble());
        assertEquals(2.0, node.get("grid_params").get("blanking_distance").asDouble());
        assertEquals(30, node.get("width").asInt());
        assertEquals(20, node.get("height").asInt());
        assertEquals(grid.bounds(), McpAssemblers.toGeoBounds(node.get("bounds")));
    }

    @Test
    void scriptSchema_embeddedScript_isMarkedEmbedded() {
        ScriptSchema embedded = new ScriptSchema("mark.py", "Mark", null, List.of("csv"), null, List.of(), true);
        ScriptSchema legacy = new ScriptSchema("smooth.py", "Smooth", null, List.of("csv"), null, List.of(), false);

        assertTrue(McpAssemblers.scriptSchema(embedded).get("embedded").asBoolean());
        assertFalse(McpAssemblers.scriptSchema(legacy).get("embedded").asBoolean());
    }

    @Test
    void fileSampling_times_areIsoTextInUtc() {
        FileSampling sampling = new FileSampling(1_767_000_000.123, 1_767_000_010.0, 10.0, null, null);

        ObjectNode node = McpAssemblers.fileSampling(sampling);

        assertEquals("2025-12-29T09:20:00.123Z", node.get("start_time").asText());
        assertEquals("2025-12-29T09:20:10Z", node.get("end_time").asText());
        assertEquals(9.877, node.get("duration_seconds").asDouble());
    }

    @Test
    void toGridFilter_emptyNode_returnsDefaultFilter() {
        assertEquals(DEFAULT_FILTER, McpAssemblers.toGridFilter(McpAssemblers.newNode(), DEFAULT_FILTER));
    }

    @Test
    void toGridFilter_someOptions_keepsDefaultsOfTheRest() {
        ObjectNode node = McpAssemblers.newNode();
        node.put("range_max", 10.0);
        node.put("smoothing", false);
        node.put("palette", "linear");

        GridFilter filter = McpAssemblers.toGridFilter(node, DEFAULT_FILTER);

        assertEquals(new GridFilter(-1.5, 10.0, true, false, false, "linear", "vivid_rainbow"), filter);
    }

    @Test
    void toGridFilter_rangeMinNotLessThanDefaultMax_throws() {
        ObjectNode node = McpAssemblers.newNode();
        node.put("range_min", 2.5);

        assertThrows(IllegalArgumentException.class, () -> McpAssemblers.toGridFilter(node, DEFAULT_FILTER));
    }

    @Test
    void gridFilter_filter_hasEveryOption() {
        ObjectNode node = McpAssemblers.gridFilter(DEFAULT_FILTER);

        assertEquals(-1.5, node.get("range_min").asDouble());
        assertEquals(2.5, node.get("range_max").asDouble());
        assertTrue(node.get("analytic_signal").asBoolean());
        assertFalse(node.get("hill_shading").asBoolean());
        assertTrue(node.get("smoothing").asBoolean());
        assertEquals("histogram", node.get("palette").asText());
        assertEquals("vivid_rainbow", node.get("spectrum").asText());
    }

    @Test
    void getIntArray_numbers_returnsInts() {
        ObjectNode args = McpAssemblers.newNode();
        args.putArray("indices").add(5).add(20);

        assertArrayEquals(new int[]{5, 20}, McpAssemblers.getIntArray(args, "indices"));
    }

    @Test
    void getIntArray_noField_returnsNull() {
        assertNull(McpAssemblers.getIntArray(McpAssemblers.newNode(), "indices"));
    }

    @Test
    void getIntArray_notNumbers_throws() {
        ObjectNode textItem = McpAssemblers.newNode();
        textItem.putArray("indices").add(5).add("20");
        ObjectNode notArray = McpAssemblers.newNode();
        notArray.put("indices", 5);

        assertThrows(IllegalArgumentException.class, () -> McpAssemblers.getIntArray(textItem, "indices"));
        assertThrows(IllegalArgumentException.class, () -> McpAssemblers.getIntArray(notArray, "indices"));
    }

    @Test
    void getDoubleArray_nullItem_returnsNan() {
        ObjectNode args = McpAssemblers.newNode();
        args.putArray("values").add(1.5).addNull().add(7);

        assertArrayEquals(new double[]{1.5, Double.NaN, 7}, McpAssemblers.getDoubleArray(args, "values"));
    }

    @Test
    void getDoubleArray_noField_returnsNull() {
        assertNull(McpAssemblers.getDoubleArray(McpAssemblers.newNode(), "values"));
    }

    @Test
    void getDoubleArray_textItem_throws() {
        ObjectNode args = McpAssemblers.newNode();
        args.putArray("values").add(1.5).add("7");

        assertThrows(IllegalArgumentException.class, () -> McpAssemblers.getDoubleArray(args, "values"));
    }

    @Test
    void seriesValues_nan_writesNull() {
        ArrayNode node = McpAssemblers.seriesValues(new double[]{1.5, Double.NaN, 7});

        assertEquals("[1.5,null,7.0]", node.toString());
    }

    @Test
    void gprSamples_nan_writesNull() {
        ArrayNode node = McpAssemblers.gprSamples(new double[][]{{1, 2}, {Double.NaN, 4}});

        assertEquals("[[1.0,2.0],[null,4.0]]", node.toString());
    }
}
