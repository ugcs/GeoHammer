package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.TraceKey;
import com.ugcs.geohammer.model.element.BaseObject;
import com.ugcs.geohammer.model.element.FoundPlace;
import com.ugcs.geohammer.model.event.WhatChanged;
import com.ugcs.geohammer.util.AuxElements;
import com.ugcs.geohammer.util.Check;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

@Service
public class MarkService {

    private final Model model;

    public MarkService(Model model) {
        this.model = Check.notNull(model);
    }

    public int[] getMarks(SgyFile file) {
        Check.notNull(file);

        return AuxElements.getMarkIndices(file.getAuxElements()).stream()
                .mapToInt(Integer::intValue)
                .sorted()
                .toArray();
    }

    // returns the number of placed marks: an index that already has a mark
    // or is outside the file is skipped
    public int addMarks(SgyFile file, int[] valueIndices) {
        Check.notNull(file);
        Check.notNull(valueIndices);

        Set<Integer> markIndices = AuxElements.getMarkIndices(file.getAuxElements());
        int numValues = file.numTraces();
        int numAdded = 0;
        for (int valueIndex : valueIndices) {
            if (valueIndex < 0 || valueIndex >= numValues) {
                continue;
            }
            if (markIndices.add(valueIndex)) {
                file.getAuxElements().add(new FoundPlace(new TraceKey(file, valueIndex), model));
                numAdded++;
            }
        }
        if (numAdded > 0) {
            file.setUnsaved(true);
            model.updateAuxElements();
            model.publishEvent(new WhatChanged(this, WhatChanged.Change.justdraw));
        }
        return numAdded;
    }

    // removes all marks when value indices are not set; returns the number of removed marks
    public int removeMarks(SgyFile file, int @Nullable [] valueIndices) {
        Check.notNull(file);

        Set<Integer> toRemove = null;
        if (valueIndices != null) {
            toRemove = new HashSet<>(valueIndices.length);
            for (int valueIndex : valueIndices) {
                toRemove.add(valueIndex);
            }
        }

        int numRemoved = 0;
        Iterator<BaseObject> it = file.getAuxElements().iterator();
        while (it.hasNext()) {
            if (it.next() instanceof FoundPlace mark
                    && (toRemove == null || toRemove.contains(mark.getTraceIndex()))) {
                it.remove();
                numRemoved++;
            }
        }

        if (numRemoved > 0) {
            file.setUnsaved(true);
            model.updateAuxElements();
            model.publishEvent(new WhatChanged(this, WhatChanged.Change.justdraw));
        }
        return numRemoved;
    }
}
