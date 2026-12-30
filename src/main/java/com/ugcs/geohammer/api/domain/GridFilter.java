package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;

@ApiDoc("Display options of a grid.")
public record GridFilter(
        @ApiDoc("""
                Lower bound of the color scale, in the unit of the series: values below it get the first color. The
                bounds are not applied when the analytic signal is shown.""")
        double rangeMin,

        @ApiDoc("Upper bound of the color scale, not below `rangeMin`: values above it get the last color.")
        double rangeMax,

        @ApiDoc("""
                Whether the magnitude of the analytic signal of the grid is shown in place of its values; the color
                scale spans the signal then.""")
        boolean analyticSignal,

        @ApiDoc("Whether hill shading is applied to the colors of the grid.")
        boolean hillShading,

        @ApiDoc("Whether Gaussian smoothing is applied to the grid.")
        boolean smoothing,

        @ApiDoc("How the colors are spread over the range, one of `listPalettes()`.")
        String palette,

        @ApiDoc("Colors of the scale, one of `listSpectrums()`.")
        String spectrum
) {

    public GridFilter {
        Check.notNull(palette);
        Check.notNull(spectrum);
    }
}
