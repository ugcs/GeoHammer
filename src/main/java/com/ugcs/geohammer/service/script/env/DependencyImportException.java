package com.ugcs.geohammer.service.script.env;

import java.nio.file.Path;

public class DependencyImportException extends Exception {

	public DependencyImportException(String moduleName, Path requirementsFile) {
		super("Module '" + moduleName + "' cannot be imported with the packages of "
				+ requirementsFile.getFileName());
	}
}
