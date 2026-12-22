package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.api.domain.Aggregation;
import com.ugcs.geohammer.api.domain.FilterType;
import com.ugcs.geohammer.api.domain.SeriesStats;
import com.ugcs.geohammer.api.domain.ValueRange;
import com.ugcs.geohammer.chart.csv.SensorLineChart;
import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.Semantic;
import com.ugcs.geohammer.util.AuxElements;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class SeriesService {

    private final Model model;

    public SeriesService(Model model) {
        this.model = Check.notNull(model);
    }

    public Column getColumn(SgyFile file, String seriesName) {
        Check.notNull(file);
        return GeoData.getColumn(file.getGeoData(), seriesName);
    }

    public Column requireColumn(SgyFile file, String seriesName) {
        Column column = getColumn(file, seriesName);
        Check.condition(column != null, "Series not found: " + seriesName);
        return column;
    }

    private String getMarkSeriesName(SgyFile file) {
        ColumnSchema schema = GeoData.getSchema(file.getGeoData());
        return schema != null
                ? schema.getHeaderBySemantic(Semantic.MARK.getName())
                : null;
    }

    private boolean isMarkSeries(SgyFile file, String seriesName) {
        return Objects.equals(seriesName, getMarkSeriesName(file));
    }

    private void syncMarkSeries(SgyFile file) {
        Check.notNull(file);
        Set<Integer> marks = AuxElements.getMarkIndices(file.getAuxElements());
        List<GeoData> values = file.getGeoData();
        for (int i = 0; i < values.size(); i++) {
            values.get(i).setMark(marks.contains(i));
        }
    }

    private void checkRange(SgyFile file, ValueRange range) {
        Check.notNull(file);
        Check.notNull(range);

        List<GeoData> values = file.getGeoData();
        Check.rangeInBounds(range.start(), range.size(), values.size());
    }

    public double[] getValues(SgyFile file, String seriesName, ValueRange range) {
        requireColumn(file, seriesName);
        checkRange(file, range);

        if (isMarkSeries(file, seriesName)) {
            syncMarkSeries(file);
        }

        List<GeoData> values = file.getGeoData();
        double[] seriesValues = new double[range.size()];
        for (int i = range.start(); i < range.end(); i++) {
			Number number = values.get(i).getNumber(seriesName);
            seriesValues[i - range.start()] = number != null
                    ? number.doubleValue()
                    : Double.NaN;
        }
        return seriesValues;
    }

    public double[] getDecimatedValues(SgyFile file, String seriesName, int bucketSize,
            Aggregation aggregation, ValueRange range) {
        requireColumn(file, seriesName);
        checkRange(file, range);

        Check.condition(bucketSize > 0, "Bucket size must be positive");
        Check.notNull(aggregation);

        if (isMarkSeries(file, seriesName)) {
            syncMarkSeries(file);
        }

        List<GeoData> values = file.getGeoData();
        int numBuckets = (range.size() + bucketSize - 1) / bucketSize;
        double[] decimated = new double[numBuckets];
        for (int k = 0; k < numBuckets; k++) {
            int bucketFrom = range.start() + k * bucketSize;
            int bucketTo = Math.min(bucketFrom + bucketSize, range.end());

            double aggregated = 0;
            int n = 0;
            for (int i = bucketFrom; i < bucketTo; i++) {
                Number number = values.get(i).getNumber(seriesName);
                if (number == null) {
                    continue;
                }

                double value = number.doubleValue();
                aggregated = switch (aggregation) {
                    case MEAN -> aggregated + value;
                    case MIN -> n == 0 ? value : Math.min(aggregated, value);
                    case MAX -> n == 0 ? value : Math.max(aggregated, value);
                    case FIRST -> n == 0 ? value : aggregated;
                };
                n++;
            }
            if (n == 0) {
                decimated[k] = Double.NaN;
            } else if (aggregation == Aggregation.MEAN) {
                decimated[k] = aggregated / n;
            } else {
                decimated[k] = aggregated;
            }
        }
        return decimated;
    }

    public void setValues(SgyFile file, String seriesName, double[] seriesValues, int start) {
        Column column = requireColumn(file, seriesName);
        Check.condition(!column.isReadOnly(), "Series is read-only: " + seriesName);

        if (seriesValues == null || seriesValues.length == 0) {
            return;
        }

        List<GeoData> values = file.getGeoData();
        Check.rangeInBounds(start, seriesValues.length, values.size());

        for (int i = 0; i < seriesValues.length; i++) {
            Double number = Double.isFinite(seriesValues[i])
                    ? seriesValues[i]
                    : null;
            values.get(start + i).setValue(seriesName, number);
        }
    }

    public void setValues(SgyFile file, String seriesName, double[] seriesValues) {
        setValues(file, seriesName, seriesValues, 0);
    }

    public SeriesStats getStats(SgyFile file, String seriesName, ValueRange range) {
        requireColumn(file, seriesName);
        checkRange(file, range);

        if (isMarkSeries(file, seriesName)) {
            syncMarkSeries(file);
        }

        List<GeoData> values = file.getGeoData();
        double[] numbers = new double[range.size()];
        double sum = 0;
        int n = 0;
        for (int i = range.start(); i < range.end(); i++) {
            Number number = values.get(i).getNumber(seriesName);
            if (number != null) {
                numbers[n] = number.doubleValue();
                sum += numbers[n];
                n++;
            }
        }
        if (n == 0) {
            return SeriesStats.ofNulls(range);
        }

        Arrays.sort(numbers, 0, n);
        double mean = sum / n;
        double variance = 0;
        for (int i = 0; i < n; i++) {
            variance += (numbers[i] - mean) * (numbers[i] - mean);
        }

        return new SeriesStats(
                range,
                range.size() - n,
                numbers[0],
                numbers[n - 1],
                mean,
                Math.sqrt(variance / n),
                numbers[n / 2],
                getPercentile(numbers, n, 1),
                getPercentile(numbers, n, 5),
                getPercentile(numbers, n, 25),
                getPercentile(numbers, n, 75),
                getPercentile(numbers, n, 95),
                getPercentile(numbers, n, 99));
    }

    private static double getPercentile(double[] sortedValues, int numValues, int percent) {
        return sortedValues[Math.min(numValues - 1, (int) (percent / 100.0 * numValues))];
    }

    private SensorLineChart requireChart(SgyFile file) {
        if (!(model.getChart(file) instanceof SensorLineChart chart)) {
            throw new IllegalArgumentException("File has no series charts");
        }
        return chart;
    }

    private SensorLineChart requireSeriesChart(SgyFile file, String seriesName) {
        SensorLineChart chart = requireChart(file);
        Set<String> seriesNames = chart.getSeriesNames();
        Check.condition(seriesNames.contains(seriesName), "Series has no chart: " + seriesName
                + "; series with charts: " + String.join(", ", seriesNames));
        return chart;
    }

    public @Nullable String getSelectedSeriesName(SgyFile file) {
        return model.getChart(file) instanceof SensorLineChart chart
                ? chart.getSelectedSeriesName()
                : null;
    }

    public void selectSeries(SgyFile file, String seriesName) {
        SensorLineChart chart = requireSeriesChart(file, seriesName);
        model.selectAndScrollToChart(chart);
        chart.selectChart(seriesName);
    }

    public void createSeries(SgyFile file, String seriesName, @Nullable String unit) {
        Check.notNull(file);
        Check.notEmpty(seriesName, "Series name not specified");

        List<GeoData> values = file.getGeoData();
        Column column = GeoData.addColumn(values, new Column(seriesName));
        Check.condition(column != null, "Cannot create series, it may already exist");
        column.setDisplay(true);
        if (!Strings.isNullOrEmpty(unit)) {
            column.setUnit(unit);
        }
    }

    public void removeSeries(SgyFile file, String seriesName) {
        SensorLineChart chart = requireChart(file);
        Column column = requireColumn(file, seriesName);
        Check.condition(!column.isReadOnly(), "Cannot remove read-only series: " + seriesName);

        chart.removeFileColumn(seriesName);
    }

    // returns the name of the series the result is written to
    public String filterSeries(SgyFile file, String seriesName, FilterType filterType, int filterParameter) {
        Check.notNull(file);
        Check.notEmpty(seriesName);
        Check.notNull(filterType);

        String filteredSuffix = switch (filterType) {
            case LOW_PASS -> "_LPF";
            case TIME_LAG -> "_LAG";
            case RUNNING_MEDIAN -> "_RM";
        };
        // a filter applied to its own result filters the source series again and overwrites the result
        String sourceName = seriesName.endsWith(filteredSuffix)
                ? seriesName.substring(0, seriesName.length() - filteredSuffix.length())
                : seriesName;
        SensorLineChart chart = requireSeriesChart(file, sourceName);
        switch (filterType) {
            case LOW_PASS -> {
                Check.condition(filterParameter >= 0, "Filter length must be non-negative");
                chart.applyLowPass(sourceName, filterParameter);
            }
            case TIME_LAG -> chart.applyTimeLag(sourceName, filterParameter);
            case RUNNING_MEDIAN -> {
                Check.condition(filterParameter > 0, "Window size must be positive");
                chart.applyRunningMedian(sourceName, filterParameter);
            }
        }
        return sourceName + filteredSuffix;
    }
}
