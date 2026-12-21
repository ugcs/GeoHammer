package com.ugcs.geohammer.mcp;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class McpSessionTest {

    private static final String PATH_A = "/data/a.csv";

    private static final String PATH_B = "/data/b.csv";

    @Test
    void checkWrite_fileNotRead_passes() {
        assertDoesNotThrow(() -> newSession().checkWrite(PATH_A, 5));
    }

    @Test
    void checkWrite_versionAsRead_passes() {
        McpSession session = newSession();
        session.trackRead(PATH_A, 5);

        assertDoesNotThrow(() -> session.checkWrite(PATH_A, 5));
    }

    @Test
    void checkWrite_versionChangedSinceRead_throws() {
        McpSession session = newSession();
        session.trackRead(PATH_A, 5);

        assertThrows(FileModifiedException.class, () -> session.checkWrite(PATH_A, 6));
        assertDoesNotThrow(() -> session.checkWrite(PATH_B, 6));
    }

    @Test
    void removeFile_closedFile_dropsReadVersion() {
        McpSession session = newSession();
        session.trackRead(PATH_A, 5);

        session.removeFile(PATH_A);

        assertDoesNotThrow(() -> session.checkWrite(PATH_A, 6));
    }

    @Test
    void renameFile_renamedFile_keepsReadVersion() {
        McpSession session = newSession();
        session.trackRead(PATH_A, 5);

        session.renameFile(PATH_A, PATH_B);

        assertDoesNotThrow(() -> session.checkWrite(PATH_A, 6));
        assertThrows(FileModifiedException.class, () -> session.checkWrite(PATH_B, 6));
    }

    private static McpSession newSession() {
        return new McpSession("session", Instant.now());
    }
}
