package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.format.GeoData;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.io.csv.CsvReader;
import com.ugcs.geohammer.io.csv.CsvWriter;
import com.ugcs.geohammer.model.Column;
import com.ugcs.geohammer.model.ColumnSchema;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.Semantic;
import com.ugcs.geohammer.model.TraceKey;
import com.ugcs.geohammer.model.element.BaseObject;
import com.ugcs.geohammer.model.element.FoundPlace;
import com.ugcs.geohammer.util.AuxElements;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.FileNames;
import com.ugcs.geohammer.util.Nulls;
import com.ugcs.geohammer.util.Numbers;
import com.ugcs.geohammer.util.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class CsvService {

    private final Model model;

    public CsvService(Model model) {
        this.model = Check.notNull(model);
    }

    public Path exportCsv(SgyFile file, List<String> seriesNames) throws IOException {
        Check.notNull(file);

        File source = file.getFile();
        String prefix = source != null
                ? FileNames.removeExtension(source.getName()) + "-"
                : "geohammer-";
        Path tempPath = Files.createTempFile(prefix, ".csv");
        return exportCsv(file, tempPath, seriesNames);
    }

    public Path exportCsv(SgyFile file, Path exportPath, List<String> seriesNames) throws IOException {
        Check.notNull(file);
        Check.notNull(exportPath);
        Check.condition(!(file instanceof TraceFile),
                "CSV export is not supported for GPR files");

        // a copy: an edit in the app while the file is written must not break the iteration
        List<GeoData> values = new ArrayList<>(file.getGeoData());
        ColumnSchema schema = GeoData.getSchema(values);
        if (schema == null) {
            throw new IllegalArgumentException("File has no series");
        }

        List<String> headers = new ArrayList<>();
        if (Nulls.isNullOrEmpty(seriesNames)) {
            for (Column column : schema) {
                headers.add(column.getHeader());
            }
        } else {
            for (String seriesName : seriesNames) {
                Check.condition(schema.getColumn(seriesName) != null,
                        "Series not found: " + seriesName);
                if (!headers.contains(seriesName)) {
                    headers.add(seriesName);
                }
            }
        }
        // marks are kept apart from the mark series until the file is saved
        String markHeader = schema.getHeaderBySemantic(Semantic.MARK.getName());
        Set<Integer> marks = AuxElements.getMarkIndices(file.getAuxElements());

        try (CsvWriter writer = new CsvWriter(Files.newBufferedWriter(exportPath))) {
            writer.writeFields(headers);
            List<String> row = new ArrayList<>(headers.size());
            for (int i = 0; i < values.size(); i++) {
                row.clear();
                for (String header : headers) {
                    if (header.equals(markHeader)) {
                        row.add(marks.contains(i) ? "1" : "0");
                    } else {
                        Object value = values.get(i).getValue(header);
                        row.add(value != null ? value.toString() : Strings.empty());
                    }
                }
                writer.writeFields(row);
            }
        }
        return exportPath;
    }

    // writes the columns of a CSV file to the series of the same names, row N to value N: an existing
    // series is overwritten, an unknown header creates a series; all the columns when no names are set.
    // Values are streamed into the file, so a failed import leaves it partially changed
    public void importCsv(SgyFile file, Path importPath, List<String> seriesNames) throws IOException {
        Check.notNull(file);
        Check.condition(!(file instanceof TraceFile),
                "CSV import is not supported for GPR files");
        Check.notNull(importPath);
        Check.condition(Files.isRegularFile(importPath),
                "File not found: " + importPath);

        List<GeoData> values = file.getGeoData();
        ColumnSchema schema = GeoData.getSchema(values);
        if (schema == null) {
            throw new IllegalArgumentException("File has no data");
        }

        try (CsvReader reader = new CsvReader(Files.newBufferedReader(importPath))) {
            List<String> headers = reader.readFields();
            if (Nulls.isNullOrEmpty(headers)) {
                throw new IllegalArgumentException("CSV file is empty: " + importPath);
            }
            List<String> importHeaders = Nulls.isNullOrEmpty(seriesNames)
                    ? headers
                    : seriesNames;
            int[] csvIndices = new int[importHeaders.size()];
            int[] valueIndices = new int[importHeaders.size()];
            boolean[] hasNumbers = new boolean[importHeaders.size()];
            List<Column> newColumns = new ArrayList<>();
            for (int j = 0; j < importHeaders.size(); j++) {
                String header = importHeaders.get(j);

                Check.condition(!Strings.isNullOrBlank(header),
                        "CSV has a blank header in column " + (j + 1));
                int csvIndex = headers.indexOf(header);
                Check.condition(csvIndex != -1,
                        "Column not found in CSV: " + header
                        + ", available columns: " + String.join(", ", headers));
                Check.condition(headers.lastIndexOf(header) == csvIndex,
                        "CSV has a duplicate header: " + header);

                csvIndices[j] = csvIndex;
                if (schema.getColumn(header) == null) {
                    newColumns.add(GeoData.addColumn(values, new Column(header)));
                }
                valueIndices[j] = schema.getColumnIndex(header);
            }

            int numValues = values.size();
            int row = 0;
            List<String> fields;
            while ((fields = reader.readFields()) != null) {
                Check.condition(row < numValues, "CSV has more rows than the file has values ("
                        + numValues + "); the import needs exactly one row per value in file order");
                Check.condition(fields.size() == headers.size(), "Row " + (row + 2) + " has "
                        + fields.size() + " fields, expected " + headers.size());

                GeoData value = values.get(row);
                for (int j = 0; j < csvIndices.length; j++) {
                    Object v = parseValue(fields.get(csvIndices[j]));
                    if (v instanceof Number) {
                        hasNumbers[j] = true;
                    }
                    value.setValue(valueIndices[j], v);
                }
                row++;
            }
            Check.condition(row == numValues, "CSV has " + row + " rows but the file has " + numValues
                    + " values; the import needs exactly one row per value in file order");

            // a created series is shown when it has numbers
            for (int j = 0; j < importHeaders.size(); j++) {
                Column column = schema.getColumn(importHeaders.get(j));
                if (newColumns.contains(column)) {
                    column.setDisplay(hasNumbers[j]);
                }
            }
            String markHeader = schema.getHeaderBySemantic(Semantic.MARK.getName());
            if (markHeader != null && importHeaders.contains(markHeader)) {
                rebuildMarks(file);
            }
        }
    }

    private static @Nullable Object parseValue(String s) {
        Numbers.ParseResult parsed = Numbers.parseNumber(s);
        if (parsed.valid()) {
            return parsed.number();
        }
        String text = s.strip();
        return text.equalsIgnoreCase("nan") ? null : text;
    }

    // replaces the marks of the file with the marks of its mark series
    private void rebuildMarks(SgyFile file) {
        List<BaseObject> auxElements = file.getAuxElements();
        auxElements.removeIf(element -> element instanceof FoundPlace);
        List<GeoData> values = file.getGeoData();
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i).getMarkOrDefault(false)) {
                auxElements.add(new FoundPlace(new TraceKey(file, i), model));
            }
        }
    }
}
