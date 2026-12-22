package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.Loader;
import com.ugcs.geohammer.chart.Chart;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Result;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Tasks;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;

@Service
public class FileService {

    private static final Duration OPEN_TIMEOUT = Duration.ofMinutes(2);

    private final Model model;

    private final Loader loader;

    public FileService(Model model, Loader loader) {
        this.model = Check.notNull(model);
        this.loader = Check.notNull(loader);
    }

    public @Nullable String getPath(SgyFile file) {
        if (file == null) {
            return null;
        }
        File source = file.getFile();
        if (source == null) {
            return null;
        }
        return source.getAbsolutePath();
    }

    private static List<String> toPaths(List<SgyFile> files) {
        if (files == null) {
            return List.of();
        }
        List<String> paths = new ArrayList<>(files.size());
        for (SgyFile file : files) {
            File source = file.getFile();
            if (source != null) {
                paths.add(source.getAbsolutePath());
            }
        }
        return paths;
    }

    public SgyFile resolveFile(String path) {
        List<SgyFile> files = model.getFileManager().getFiles();
        if (files.isEmpty()) {
            throw new IllegalArgumentException("No open files");
        }
        if (Strings.isNullOrEmpty(path)) {
            throw new IllegalArgumentException("File path not specified; open files: "
                    + String.join(", ", toPaths(files)));
        }

        for (SgyFile file : files) {
            File source = file.getFile();
            if (source != null && (source.getName().equals(path)
                    || source.getAbsolutePath().equals(path))) {
                return file;
            }
        }
        throw new IllegalArgumentException("File is not open: " + path + "; open files: "
                + String.join(", ", toPaths(files)));
    }

    public TraceFile resolveGprFile(String path) {
        if (resolveFile(path) instanceof TraceFile traceFile) {
            return traceFile;
        }
        throw new IllegalArgumentException("File is not a GPR file");
    }

    // opens a file without dialogs and waits until it is open; a file that is already open is
    // selected and not reloaded. Waits for the FX thread, so it is never called from it
    public SgyFile openFile(String path) throws IOException {
        Tasks.checkNotOnFx();

        File file = new File(path).getAbsoluteFile();
        if (file.isDirectory()) {
            throw new IllegalArgumentException("Path is a directory, specify a file: " + file);
        }
        if (!file.isFile()) {
            throw new IllegalArgumentException("File not found: " + file);
        }

        SgyFile alreadyOpen = model.getFileManager().getFile(file);
        if (alreadyOpen != null) {
            Tasks.submitOnFxAndAwait(() -> selectFile(alreadyOpen));
            return alreadyOpen;
        }

        // the loader builds its progress UI, so it is started in the FX thread
        Future<Map<File, Result<File>>> loading = Tasks.submitOnFxAndAwait(()
                -> loader.load(List.of(file), false));

        Map<File, Result<File>> results;
        try {
            results = Tasks.awaitCompletion(loading, OPEN_TIMEOUT);
        } catch (TimeoutException e) {
            throw new IOException("Opening " + file.getName() + " is still in progress after "
                    + OPEN_TIMEOUT.toSeconds() + " seconds", e);
        }
        // the loader has no result for a file skipped after a cancellation
        Result<File> result = results.get(file);
        if (result == null) {
            throw new CancellationException("Opening " + file.getName() + " was cancelled");
        }
        if (result.isError()) {
            Exception error = result.error();
            throw new IOException("Can't open file " + file.getName() + ": " + error.getMessage(), error);
        }
        File openedSource = Check.notNull(result.value());
        // the chart is created in a queued FX task: the file is open after it
        SgyFile openedFile = Tasks.submitOnFxAndAwait(() -> model.getFileManager().getFile(openedSource));
        if (openedFile == null) {
            throw new IllegalStateException("File was not added to the open files: " + openedSource.getName());
        }
        return openedFile;
    }

    public void selectFile(SgyFile file) {
        Chart chart = model.getChart(file);
        if (chart != null) {
            model.selectAndScrollToChart(chart);
        }
    }

    public @Nullable SgyFile getSelectedFile() {
        return model.getCurrentFile();
    }
}
