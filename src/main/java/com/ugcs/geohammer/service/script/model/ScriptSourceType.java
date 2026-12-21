package com.ugcs.geohammer.service.script.model;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.util.Check;

public enum ScriptSourceType {
	DATA,
	RAW;

	public static ScriptSourceType of(SgyFile file, ScriptMetadata metadata) {
		Check.notNull(file);
		Check.notNull(metadata);

		if (metadata.embedded() && (file instanceof CsvFile || file instanceof NmeaFile)) {
			return DATA;
		}
		return RAW;
	}
}
