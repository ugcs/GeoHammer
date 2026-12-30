package com.ugcs.geohammer.api.domain;

import com.ugcs.geohammer.api.ApiDoc;
import org.jspecify.annotations.Nullable;

@ApiDoc("Outcome of a script run.")
public record ScriptResult(
		@ApiDoc("Whether the run ended without an error.")
		boolean succeeded,

		@ApiDoc("What the script printed; the last 20000 characters of a long output.")
		String output,

		@ApiDoc("Reason of the failure; `None` for a run that succeeded.")
		@Nullable String error) {
}
