package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

public record FileSummary(
        @Nullable String name,
        @Nullable String path,
        FileType type,
        @Nullable String templateName,
        int numValues,
        int numLines,
        int numSeries,
        // changes with every modification of the file and is never used again
        long version,
        boolean unsaved,
        // locked by another caller: a call on the file waits for the lock
        boolean locked,
        boolean selected
) {

    public FileSummary {
        Check.notNull(type);
    }
}
