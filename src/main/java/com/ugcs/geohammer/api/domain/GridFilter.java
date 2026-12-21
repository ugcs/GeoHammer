package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;

public record GridFilter(
        // bounds of the color scale in series units; not applied when the analytic signal is shown
        double rangeMin,
        double rangeMax,
        boolean analyticSignal,
        boolean hillShading,
        boolean smoothing,
        // names as listed by the API
        String palette,
        String spectrum
) {

    public GridFilter {
        Check.notNull(palette);
        Check.notNull(spectrum);
    }
}
