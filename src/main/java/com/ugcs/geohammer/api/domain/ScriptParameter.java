package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;

import org.jspecify.annotations.Nullable;

import java.util.List;

@ApiDoc("A parameter of a stored script.")
public record ScriptParameter(
        @ApiDoc("""
                Name the script gets the value by: `script_context.params().get(name)`, which is `None` for a
                parameter without a value.""")
        String name,

        @ApiDoc("Label of the parameter in the app; the name when not set.")
        @Nullable String displayName,

        @ApiDoc("What the parameter does.")
        @Nullable String description,

        @ApiDoc("""
                One of `listScriptParameterTypes()`: `STRING`, `INTEGER`, `DOUBLE`, `BOOLEAN` (`true` or `false`),
                `ENUM` (one of `enumValues`), `COLUMN_NAME` (a series name of the file), `LINE_INDEX` (a line index
                of the file), `FILE_PATH` and `FOLDER_PATH` (an existing file or folder, not an output of the
                script), `ORIGINAL_PATH` (set by GeoHammer: the path of the processed file). The script gets an
                `int` for `INTEGER` and `LINE_INDEX`, a `float` for `DOUBLE`, a `bool` for `BOOLEAN` and a `str` for
                the rest.""")
        String type,

        @ApiDoc("Whether a run fails when the parameter has no value.")
        boolean required,

        @ApiDoc("""
                Value as text, such as `10`, `5.0`, `MEDIAN` or `false`, that the app offers to the user and a hidden
                parameter gets. `run` does not fill it in: a visible parameter that is not passed has no value.""")
        @Nullable String defaultValue,

        @ApiDoc("Allowed values of an `ENUM` parameter.")
        @Nullable List<String> enumValues,

        @ApiDoc("Lower bound of a numeric parameter.")
        @Nullable Double min,

        @ApiDoc("Upper bound of a numeric parameter.")
        @Nullable Double max,

        @ApiDoc("""
                Whether the user sets the value in the app and `run` takes it; when not set, a parameter that takes
                its value from the processed file is hidden and any other is shown. A hidden parameter gets
                `defaultValue`, which a required one must have; an `ORIGINAL_PATH` parameter is never visible.""")
        @Nullable Boolean visible,

        @ApiDoc("""
                For a `COLUMN_NAME` parameter: semantic of the series, one of `listSemantics()`, whose name the
                parameter gets from each processed file; the name of the semantic when the file has no such series.
                Not set together with `defaultValue`.""")
        @Nullable String semantic
) {
}
