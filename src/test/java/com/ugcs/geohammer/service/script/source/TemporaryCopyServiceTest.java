package com.ugcs.geohammer.service.script.source;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.ugcs.geohammer.format.nmea.NmeaFile;
import com.ugcs.geohammer.model.IndexRange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemporaryCopyServiceTest {

	private static final List<String> SENTENCES = List.of(
			"$GPRMC,120000.00,A,5657.0000,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120000.00,5657.0000,N,02406.0000,E,1,08,0.9,12.5,M,20.0,M,,",
			"$GPRMC,120001.00,A,5657.0010,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120001.00,5657.0010,N,02406.0000,E,2,08,0.9,12.5,M,20.0,M,,",
			"$GPRMC,120002.00,A,5657.0020,N,02406.0000,E,1.5,90.0,281026,,,A",
			"$GPGGA,120002.00,5657.0020,N,02406.0000,E,4,08,0.9,12.5,M,20.0,M,,");

	private final TemporaryCopyService temporaryCopyService = new TemporaryCopyService(null);

	@TempDir
	Path directory;

	@Test
	void copiesWholeFileInItsFormat() throws IOException {
		NmeaFile file = openNmeaFile();

		File copy = temporaryCopyService.create(file, null);
		try {
			assertTrue(copy.getName().endsWith(".nmea"), copy.getName());
			assertEquals(3, openCopy(copy).numTraces());
		} finally {
			temporaryCopyService.delete(copy);
		}
		assertFalse(copy.exists());
	}

	@Test
	void copiesOnlyRowsOfLine() throws IOException {
		NmeaFile file = openNmeaFile();

		File copy = temporaryCopyService.create(file, new IndexRange(1, 3));
		try {
			assertEquals(2, openCopy(copy).numTraces());
		} finally {
			temporaryCopyService.delete(copy);
		}
	}

	private NmeaFile openNmeaFile() throws IOException {
		Path path = directory.resolve("log.nmea");
		Files.write(path, SENTENCES);
		NmeaFile file = new NmeaFile();
		file.open(path.toFile());
		return file;
	}

	private static NmeaFile openCopy(File copy) throws IOException {
		NmeaFile file = new NmeaFile();
		file.open(copy);
		return file;
	}
}
