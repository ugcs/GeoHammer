package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

public record SeriesSummary(
        String name,
        @Nullable String semantic,
        @Nullable String unit,
        @Nullable String description,
        boolean visible,
        boolean readOnly,
        // selected in the chart of the file
        boolean selected
) {

    public SeriesSummary {
        Check.notNull(name);
    }
}
