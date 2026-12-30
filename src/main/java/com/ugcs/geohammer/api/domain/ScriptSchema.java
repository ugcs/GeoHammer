package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;

import java.util.List;

@ApiDoc("Schema of a stored script.")
public record ScriptSchema(
        @ApiDoc("""
                Name of the script file: letters, digits, underscores and dashes, then `.py`, which `createScript`
                adds when it is missing.""")
        String fileName,

        @ApiDoc("Name of the script in the app; `None` in `createScript` gives the file name without `.py`.")
        @Nullable String displayName,

        @ApiDoc("What the script does.")
        @Nullable String description,

        @ApiDoc("""
                Templates of the files the script applies to, as `FileSummary.templateName`; `csv` is any CSV file. The
                app offers the script only for these files. An empty list in `createScript` gives `csv`.""")
        List<String> templates,

        @ApiDoc("Systems the script runs on: `win`, `mac`, `linux`; `None` for any system.")
        @Nullable List<String> operatingSystems,

        @ApiDoc("Parameters of the script.")
        List<ScriptParameter> parameters,

        @ApiDoc("Whether the script runs inside the app, through this API; `False` for a script of the legacy format.")
        boolean embedded
) {

    public ScriptSchema {
        Check.notNull(fileName);
        Check.notNull(templates);
        Check.notNull(parameters);
    }
}
