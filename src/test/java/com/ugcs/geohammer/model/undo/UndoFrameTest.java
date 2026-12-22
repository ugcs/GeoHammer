package com.ugcs.geohammer.model.undo;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.model.Model;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UndoFrameTest {

    private static final String ORIGIN = "session-1";

    @Test
    void getOrigin_fileNotLocked_returnsNull() {
        UndoFrame frame = new UndoFrame(new TestSnapshot(newFile("a.csv")));

        assertNull(frame.getOrigin());
    }

    @Test
    void getOrigin_fileLockedWithOrigin_returnsOrigin() throws Exception {
        CsvFile file = newFile("a.csv");

        UndoFrame frame = SgyFile.withLock(List.of(file), ORIGIN,
                () -> new UndoFrame(new TestSnapshot(file)));

        assertEquals(ORIGIN, frame.getOrigin());
    }

    @Test
    void getOrigin_fileLockedWithoutOrigin_returnsNull() throws Exception {
        CsvFile file = newFile("a.csv");

        UndoFrame frame = file.withLock(() -> new UndoFrame(new TestSnapshot(file)));

        assertNull(frame.getOrigin());
    }

    @Test
    void getOrigin_filesLockedWithSameOrigin_returnsOrigin() throws Exception {
        CsvFile first = newFile("a.csv");
        CsvFile second = newFile("b.csv");

        UndoFrame frame = SgyFile.withLock(List.of(first, second), ORIGIN,
                () -> new UndoFrame(List.of(new TestSnapshot(first), new TestSnapshot(second))));

        assertEquals(ORIGIN, frame.getOrigin());
    }

    @Test
    void getOrigin_oneOfTwoFilesLocked_returnsNull() throws Exception {
        CsvFile first = newFile("a.csv");
        CsvFile second = newFile("b.csv");

        UndoFrame frame = SgyFile.withLock(List.of(first), ORIGIN,
                () -> new UndoFrame(List.of(new TestSnapshot(first), new TestSnapshot(second))));

        assertNull(frame.getOrigin());
    }

    @Test
    void getOrigin_filesLockedWithDifferentOrigins_returnsNull() throws Exception {
        CsvFile first = newFile("a.csv");
        CsvFile second = newFile("b.csv");

        UndoFrame frame = SgyFile.withLock(List.of(first), ORIGIN,
                () -> SgyFile.withLock(List.of(second), "session-2",
                        () -> new UndoFrame(List.of(new TestSnapshot(first), new TestSnapshot(second)))));

        assertNull(frame.getOrigin());
    }

    private static CsvFile newFile(String name) {
        CsvFile file = new CsvFile(null);
        file.setFile(new File(name));
        return file;
    }

    private static class TestSnapshot extends FileSnapshot<CsvFile> {

        TestSnapshot(CsvFile file) {
            super(file);
        }

        @Override
        public void restoreFile(Model model) {
        }
    }
}
