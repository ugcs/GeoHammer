package com.ugcs.geohammer.model.undo;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Nulls;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

public class UndoFrame {

    private final List<UndoSnapshot> snapshots;

    @Nullable
    private final String origin;

    public UndoFrame(List<UndoSnapshot> snapshots) {
        Check.notNull(snapshots);

        this.snapshots = snapshots;
        this.origin = getLockOrigin(snapshots);
    }

    public UndoFrame(UndoSnapshot snapshot) {
        Check.notNull(snapshot);

        this.snapshots = new ArrayList<>();
        this.snapshots.add(snapshot);
        this.origin = getLockOrigin(snapshots);
    }

    public List<UndoSnapshot> getSnapshots() {
        return snapshots;
    }

    public @Nullable String getOrigin() {
        return origin;
    }

    // lock origin shared by the files of the snapshots; null when a file
    // has no lock origin or the origins differ
    private static @Nullable String getLockOrigin(List<UndoSnapshot> snapshots) {
        String origin = null;
        for (UndoSnapshot snapshot : snapshots) {
            if (!(snapshot instanceof FileSnapshot<?> fileSnapshot)) {
                return null;
            }
            String lockOrigin = fileSnapshot.getFile().getLockOrigin();
            if (lockOrigin == null || (origin != null && !origin.equals(lockOrigin))) {
                return null;
            }
            origin = lockOrigin;
        }
        return origin;
    }

    private static UndoSnapshot createSnapshot(SgyFile file) {
        if (file == null) {
            return null;
        }
        return file.createSnapshot();
    }

    public static UndoFrame of(List<UndoSnapshot> snapshots) {
        return !Nulls.isNullOrEmpty(snapshots) ? new UndoFrame(snapshots) : null;
    }

    public static UndoFrame of(UndoSnapshot snapshot) {
        return snapshot != null ? new UndoFrame(snapshot) : null;
    }

    public static UndoFrame create(Collection<SgyFile> files) {
        if (files == null) {
            return null;
        }

        List<UndoSnapshot> snapshots = new ArrayList<>(files.size());
        for (SgyFile file : files) {
            Check.notNull(file);

            UndoSnapshot snapshot = createSnapshot(file);
            if (snapshot != null) {
                snapshots.add(snapshot);
            }
        }
        return UndoFrame.of(snapshots);
    }

    public void removeSnapshots(SgyFile file) {
        Check.notNull(file);

        Iterator<UndoSnapshot> it = snapshots.iterator();
        while (it.hasNext()) {
            UndoSnapshot snapshot = it.next();
            if (snapshot instanceof FileSnapshot<?> fileSnapshot
                    && Objects.equals(fileSnapshot.getFile(), file)) {
                snapshot.discard();
                it.remove();
            }
        }
    }

    public void restore(Model model) {
        for (UndoSnapshot snapshot : snapshots) {
            snapshot.restore(model);
        }
    }

    public void discard() {
        for (UndoSnapshot snapshot : snapshots) {
            snapshot.discard();
        }
    }
}
