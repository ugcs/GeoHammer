package com.ugcs.geohammer.api.domain;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record ScriptParameter(
        // name of the option the value is passed to the script with
        String name,
        @Nullable String displayName,
        @Nullable String description,
        // name of the parameter type, as listed by the API
        String type,
        boolean required,
        @Nullable String defaultValue,
        // allowed values of an ENUM parameter
        @Nullable List<String> enumValues,
        // bounds of a numeric parameter
        @Nullable Double min,
        @Nullable Double max,
        // whether the value is set by the user; not set in a new script for the default:
        // hidden when the value is taken from the processed file, shown otherwise
        @Nullable Boolean visible,
        // role of the column whose name the parameter gets from the processed file
        @Nullable String semantic
) {
}
