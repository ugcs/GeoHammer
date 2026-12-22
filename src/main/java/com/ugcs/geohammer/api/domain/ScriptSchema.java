package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

import java.util.List;

public record ScriptSchema(
        // name of the script file, with the extension
        String fileName,
        String displayName,
        @Nullable String description,
        // templates of the files the script applies to; "csv" is any CSV file
        List<String> templates,
        // operating systems the script runs on: "win", "mac", "linux"; any system when not set
        @Nullable List<String> operatingSystems,
        List<ScriptParameter> parameters
) {

    public ScriptSchema {
        Check.notNull(fileName);
        Check.notNull(templates);
        Check.notNull(parameters);
    }
}
