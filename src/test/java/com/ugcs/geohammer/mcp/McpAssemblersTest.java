package com.ugcs.geohammer.mcp;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ugcs.geohammer.api.domain.GridFilter;
import com.ugcs.geohammer.api.domain.GridParams;
import com.ugcs.geohammer.api.domain.GridSummary;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McpAssemblersTest {

    private static final GridFilter DEFAULT_FILTER
            = new GridFilter(-1.5, 2.5, true, false, true, "histogram", "vivid_rainbow");

    @Test
    void gridSummary_grid_hasSeriesParamsAndSize() {
        GridSummary grid = new GridSummary("TMI", new GridParams(0.5, 2.0), 30, 20);

        ObjectNode node = McpAssemblers.gridSummary(grid);

        assertEquals("TMI", node.get("series_name").asText());
        assertEquals(0.5, node.get("grid_params").get("cell_size").asDouble());
        assertEquals(2.0, node.get("grid_params").get("blanking_distance").asDouble());
        assertEquals(30, node.get("width").asInt());
        assertEquals(20, node.get("height").asInt());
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
}
