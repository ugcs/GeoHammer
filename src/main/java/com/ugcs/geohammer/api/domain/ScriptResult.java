package com.ugcs.geohammer.api.domain;

public record ScriptResult(
		boolean succeeded,
		String output,
		String error) {
}
