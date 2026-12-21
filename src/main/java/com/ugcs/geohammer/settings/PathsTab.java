package com.ugcs.geohammer.settings;

import com.ugcs.geohammer.AppContext;
import com.ugcs.geohammer.model.PathSettings;
import com.ugcs.geohammer.model.template.FileTemplates;
import com.ugcs.geohammer.service.script.loader.ScriptPaths;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.view.Views;
import com.ugcs.geohammer.view.control.NodeWithTopLabel;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import org.controlsfx.validation.ValidationResult;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;

@Component
public class PathsTab implements SettingsTab {

    private static final Logger log = LoggerFactory.getLogger(PathsTab.class);

    private static final String USER_SCRIPTS_FOLDER = "User scripts folder";

    private static final String USER_TEMPLATES_FOLDER = "User templates folder";

    private final PathSettings pathSettings;

    private final ScriptPaths scriptPaths;

    private final FileTemplates fileTemplates;

    private final ExecutorService executor;

    private final VBox content;

    private final TextField userScriptsFolderInput;

    private final TextField userTemplatesFolderInput;

    public PathsTab(PathSettings pathSettings, ScriptPaths scriptPaths, FileTemplates fileTemplates,
            ExecutorService executor) {
        this.pathSettings = Check.notNull(pathSettings);
        this.scriptPaths = Check.notNull(scriptPaths);
        this.fileTemplates = Check.notNull(fileTemplates);
        this.executor = Check.notNull(executor);

        userScriptsFolderInput = new TextField();
        userScriptsFolderInput.setPromptText(PathSettings.DEFAULT_SCRIPTS_PATH.toString());

        userTemplatesFolderInput = new TextField();
        userTemplatesFolderInput.setPromptText(PathSettings.DEFAULT_TEMPLATES_PATH.toString());

        content = new VBox(SettingsView.VERTICAL_SPACING,
                createFolderRow(USER_SCRIPTS_FOLDER, userScriptsFolderInput,
                        () -> onFolderBrowse(userScriptsFolderInput, pathSettings.getUserScriptsPath())),
                createFolderRow(USER_TEMPLATES_FOLDER, userTemplatesFolderInput,
                        () -> onFolderBrowse(userTemplatesFolderInput, pathSettings.getUserTemplatesPath())));
    }

    @Override
    public Tab getTab() {
        return new Tab("Paths", content);
    }

    @Override
    public void load() {
        userScriptsFolderInput.setText(pathSettings.getUserScriptsPath().toString());
        userTemplatesFolderInput.setText(pathSettings.getUserTemplatesPath().toString());
    }

    @Override
    public ValidationResult validate() {
        return validateFolder(userScriptsFolderInput, pathSettings.getUserScriptsPath(), USER_SCRIPTS_FOLDER)
                .combine(validateFolder(userTemplatesFolderInput, pathSettings.getUserTemplatesPath(),
                        USER_TEMPLATES_FOLDER));
    }

    @Override
    public void save() {
        pathSettings.setUserScriptsPath(readFolderInput(userScriptsFolderInput));
        Path userScriptsPath = pathSettings.getUserScriptsPath();
        try {
            scriptPaths.setUserScriptsPath(userScriptsPath);
        } catch (RuntimeException e) {
            log.error("Cannot change scripts folder to {}", userScriptsPath, e);
        }

        Path previousUserTemplatesPath = pathSettings.getUserTemplatesPath();
        pathSettings.setUserTemplatesPath(readFolderInput(userTemplatesFolderInput));
        Path userTemplatesPath = pathSettings.getUserTemplatesPath();
        if (!userTemplatesPath.equals(previousUserTemplatesPath)) {
            // templates are reloaded on a folder change, so it is applied in background
            executor.submit(() -> {
                try {
                    fileTemplates.watch(userTemplatesPath);
                } catch (RuntimeException e) {
                    log.error("Cannot change templates folder to {}", userTemplatesPath, e);
                }
            });
        }
    }

    private static NodeWithTopLabel<HBox> createFolderRow(String label, TextField input, Runnable onBrowse) {
        HBox.setHgrow(input, Priority.ALWAYS);

        Button browse = new Button("Browse...");
        browse.setOnAction(event -> onBrowse.run());

        HBox inputWithBrowse = new HBox(Views.DEFAULT_SPACING, input, browse);
        inputWithBrowse.setAlignment(Pos.CENTER_LEFT);

        return new NodeWithTopLabel<>(label, inputWithBrowse);
    }

    private static ValidationResult validateFolder(TextField input, Path currentPath, String label) {
        try {
            Path path = readFolderInput(input);
            if (path != null && !path.equals(currentPath) && !Files.isDirectory(path)) {
                return ValidationResult.fromError(input, label + " does not exist");
            }
        } catch (InvalidPathException e) {
            return ValidationResult.fromError(input, label + " must be a valid path");
        }
        return new ValidationResult();
    }

    private static @Nullable Path readFolderInput(TextField input) {
        String text = Strings.trim(input.getText());
        return Strings.isNullOrEmpty(text)
                ? null
                : Path.of(text).toAbsolutePath().normalize();
    }

    private static void onFolderBrowse(TextField input, Path currentPath) {
        DirectoryChooser directoryChooser = new DirectoryChooser();
        directoryChooser.setTitle("Select folder");
        File directory = currentPath.toFile();
        if (directory.isDirectory()) {
            directoryChooser.setInitialDirectory(directory);
        }
        File selected = directoryChooser.showDialog(AppContext.stage);
        if (selected != null) {
            input.setText(selected.getAbsolutePath());
        }
    }
}
