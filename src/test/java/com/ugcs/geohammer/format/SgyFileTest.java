package com.ugcs.geohammer.format;

import com.ugcs.geohammer.format.csv.CsvFile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SgyFileTest {

    private static final String ORIGIN = "session-1";

    @Test
    void getLockOrigin_lockedWithOrigin_returnsOriginUntilUnlocked() throws Exception {
        CsvFile file = new CsvFile(null);

        String origin = SgyFile.withLock(List.of(file), ORIGIN, file::getLockOrigin);

        assertEquals(ORIGIN, origin);
        assertNull(file.getLockOrigin());
    }

    @Test
    void getLockOrigin_nestedLock_keepsOuterOrigin() throws Exception {
        CsvFile file = new CsvFile(null);

        SgyFile.withLock(List.of(file), ORIGIN, () -> {
            assertEquals(ORIGIN, file.withLock(file::getLockOrigin));
            assertEquals(ORIGIN, file.getLockOrigin());
            return null;
        });

        assertNull(file.getLockOrigin());
    }

    @Test
    void getLockOrigin_actionFails_clearsOrigin() {
        CsvFile file = new CsvFile(null);

        assertThrows(IllegalStateException.class, () -> SgyFile.withLock(List.of(file), ORIGIN, () -> {
            throw new IllegalStateException();
        }));

        assertNull(file.getLockOrigin());
    }
}
