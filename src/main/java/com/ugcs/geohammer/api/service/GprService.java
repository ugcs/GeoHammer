package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.format.gpr.Trace;
import com.ugcs.geohammer.util.Check;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class GprService {

    // mean sample values of the buckets of traceBucketSize x sampleBucketSize samples: a row per bucket
    // of traces, a value per bucket of samples; NaN for a bucket that has no samples
    public double[][] getDecimatedSamples(TraceFile file, int traceBucketSize, int sampleBucketSize,
            ValueRange traceRange, ValueRange sampleRange) {
        Check.notNull(file);
        Check.notNull(traceRange);
        Check.notNull(sampleRange);
        Check.condition(traceBucketSize > 0, "Trace bucket size must be positive");
        Check.condition(sampleBucketSize > 0, "Sample bucket size must be positive");

        List<Trace> traces = file.getTraces();
        Check.rangeInBounds(traceRange.start(), traceRange.size(), traces.size());
        Check.rangeInBounds(sampleRange.start(), sampleRange.size(), file.maxSamples());

        int numTraceBuckets = (traceRange.size() + traceBucketSize - 1) / traceBucketSize;
        int numSampleBuckets = (sampleRange.size() + sampleBucketSize - 1) / sampleBucketSize;

        double[][] rows = new double[numTraceBuckets][];
        for(int traceBucket = 0; traceBucket < numTraceBuckets; traceBucket++) {
            int traceFrom = traceRange.start() + traceBucket * traceBucketSize;
            int traceTo = Math.min(traceFrom + traceBucketSize, traceRange.end());
            double[] row = new double[numSampleBuckets];
            for(int sampleBucket = 0; sampleBucket < numSampleBuckets; sampleBucket++) {
                int sampleFrom = sampleRange.start() + sampleBucket * sampleBucketSize;
                int sampleTo = Math.min(sampleFrom + sampleBucketSize, sampleRange.end());
                double sum = 0;
                int n = 0;
                for (int i = traceFrom; i < traceTo; i++) {
                    Trace trace = traces.get(i);
                    // traces may have fewer samples than the longest one
                    int limit = Math.min(sampleTo, trace.numSamples());
                    for (int j = sampleFrom; j < limit; j++) {
                        sum += trace.getSample(j);
                        n++;
                    }
                }
                row[sampleBucket] = n > 0 ? sum / n : Double.NaN;
            }
            rows[traceBucket] = row;
        }
        return rows;
    }
}
