package com.ugcs.geohammer.model;

public final class TestFileManagers {

	private TestFileManagers() {
	}

	public static FileManager create() {
		return new FileManager(null);
	}
}
