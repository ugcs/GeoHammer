package com.ugcs.geohammer.chart.tool;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import com.ugcs.geohammer.chart.Chart;
import com.ugcs.geohammer.chart.csv.SensorLineChart;
import com.ugcs.geohammer.format.SgyFile;
import com.ugcs.geohammer.format.TraceFile;
import com.ugcs.geohammer.format.csv.CsvFile;
import com.ugcs.geohammer.format.svlog.SonarFile;
import com.ugcs.geohammer.model.Model;
import com.ugcs.geohammer.model.event.FileSelectedEvent;
import com.ugcs.geohammer.model.event.SeriesSelectedEvent;
import com.ugcs.geohammer.model.event.WhatChanged;
import com.ugcs.geohammer.service.demo.DemoSurvey;
import com.ugcs.geohammer.service.script.ScriptRunner;
import com.ugcs.geohammer.service.script.loader.ScriptMetadataLoader;
import com.ugcs.geohammer.service.script.model.ScriptExecutionException;
import com.ugcs.geohammer.service.script.model.ScriptMetadata;
import com.ugcs.geohammer.service.script.model.ScriptParameter;
import com.ugcs.geohammer.service.script.model.ScriptValidationException;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.ReentranceGuard;
import com.ugcs.geohammer.util.Strings;
import com.ugcs.geohammer.util.Templates;
import com.ugcs.geohammer.view.Dialogs;
import com.ugcs.geohammer.view.Views;
import com.ugcs.geohammer.view.status.Status;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ScriptExecutionTool extends FilterToolView {

	private static final Logger log = LoggerFactory.getLogger(ScriptExecutionTool.class);

	private static final int MAX_ERROR_OUTPUT_LINES = 15;

	private final Model model;

	private final ScriptRunner scriptRunner;

	private final ScriptMetadataLoader scriptMetadataLoader;

	private final Status status;

	private final ScriptPreferences preferences;

	private final VBox parametersBox;

	private final ComboBox<ScriptMetadata> scriptsMetadataSelector;

	private List<ScriptMetadata> scriptsMetadata = List.of();

	private final AtomicBoolean isUpdatingColumns = new AtomicBoolean(false);

	private final ReentranceGuard scriptsReloadGuard = new ReentranceGuard();

	private final Map<SgyFile, ScriptMetadata> runningScripts = new ConcurrentHashMap<>();


	public ScriptExecutionTool(Model model, ExecutorService executor, Status status, ScriptPreferences preferences,
	                           ScriptRunner scriptRunner, ScriptMetadataLoader scriptMetadataLoader) {
		super(executor);

        this.model = model;
		this.status = status;
		this.preferences = preferences;
		this.scriptRunner = scriptRunner;
		this.scriptMetadataLoader = scriptMetadataLoader;

		scriptsMetadataSelector = new ComboBox<>();
		scriptsMetadataSelector.setPromptText("Select script");
		scriptsMetadataSelector.setMaxWidth(Double.MAX_VALUE);

		parametersBox = new VBox(Views.DEFAULT_SPACING);
		parametersBox.setPadding(Views.DEFAULT_OPTIONS_INSETS);

		scriptsMetadataSelector.setCellFactory(param -> createScriptMetadataCell());
		scriptsMetadataSelector.setButtonCell(createScriptMetadataCell());
		scriptsMetadataSelector.setOnShowing(e -> scriptsReloadGuard.run(this::reloadScripts));
		scriptsMetadataSelector.setOnAction(e -> {
			if (scriptsReloadGuard.isLatched()) {
				return;
			}
			ScriptMetadata scriptMetadata = scriptsMetadataSelector.getValue();
			updateParametersBox(scriptMetadata);
			String templateName = Templates.getTemplateName(selectedFile);
			if (scriptMetadata != null && templateName != null) {
				preferences.setLastSelectedScript(templateName, scriptMetadata.filename());
			}
		});

        inputContainer.getChildren().setAll(scriptsMetadataSelector, parametersBox);

        showApply(false);
        showApplyToAll(false);

		updateView();
	}

	private ListCell<ScriptMetadata> createScriptMetadataCell() {
		return new ListCell<>() {
			@Override
			protected void updateItem(ScriptMetadata item, boolean empty) {
				super.updateItem(item, empty);
				if (item == null || empty) {
					setText(null);
				} else {
					setText(item.displayName());
				}
			}
		};
	}

	private void updateParametersBox(@Nullable ScriptMetadata scriptMetadata) {
		parametersBox.getChildren().clear();
		if (scriptMetadata != null) {
			for (ScriptParameter param : scriptMetadata.parameters()) {
				if (!param.isVisible()) {
					continue;
				}
				String initialValue = preferences.getParamValue(scriptMetadata.filename(), param.name(),
						param.defaultValue());
				parametersBox.getChildren().add(createParameterInput(param, initialValue));
			}
		}
		showApply(scriptMetadata != null);
		showApplyToAll(scriptMetadata != null);
	}

	@Override
    public boolean isVisibleFor(SgyFile file) {
        return file instanceof CsvFile || file instanceof TraceFile || file instanceof SonarFile;
    }

    @Override
    protected void onApply(ActionEvent event) {
		ScriptMetadata scriptMetadata = scriptsMetadataSelector.getValue();
        SgyFile sgyFile = selectedFile;
        if (sgyFile != null) {
            executeScript(scriptMetadata, List.of(sgyFile));
        } else {
            Dialogs.showError("No file selected",
                    "Please select a file to apply the script");
        }
    }

    @Override
    protected void onApplyToAll(ActionEvent event) {
		ScriptMetadata scriptMetadata = scriptsMetadataSelector.getValue();
        List<SgyFile> filesToProcess = getFilesToProcess(model);
        executeScript(scriptMetadata, filesToProcess);
    }

	private List<SgyFile> getFilesToProcess(Model model) {
		SgyFile sgyFile = selectedFile;
		return model.getFileManager().getFiles().stream()
                .filter(file -> Templates.equals(file, sgyFile))
                .toList();
	}

    @Override
	public void updateView() {
        SgyFile file = selectedFile;
		try {
			scriptsMetadata = loadScriptsFor(file);
		} catch (Exception e) {
			scriptsMetadata = List.of();
			Dialogs.showError("Failed to load scripts metadata", e);
		}

		showScripts(preferences.getLastSelectedScript(Templates.getTemplateName(file)));
		refreshLineSelectors(file);
		refreshExecutionStatus(file);
	}

	private List<ScriptMetadata> loadScriptsFor(@Nullable SgyFile file) throws IOException {
		List<ScriptMetadata> scripts = new ArrayList<>();
		for (ScriptMetadata metadata : scriptMetadataLoader.loadScriptMetadata()) {
			if (metadata.supportsCurrentOs() && metadata.appliesTo(file)) {
				scripts.add(metadata);
			}
		}
		return scripts;
	}

	private void reloadScripts() {
		try {
			scriptsMetadata = loadScriptsFor(selectedFile);
		} catch (IOException e) {
			log.warn("Failed to reload scripts", e);
			return;
		}
		ScriptMetadata selected = scriptsMetadataSelector.getValue();
		showScripts(selected != null ? selected.filename() : null);
		if (selected != null && scriptsMetadataSelector.getValue() == null) {
			updateParametersBox(null);
		}
	}

	private void showScripts(@Nullable String filename) {
		ScriptMetadata script = null;
		for (ScriptMetadata metadata : scriptsMetadata) {
			if (metadata.filename().equals(filename)) {
				script = metadata;
				break;
			}
		}
		scriptsMetadataSelector.getItems().setAll(scriptsMetadata);
		// JavaFX sizes the popup height before syncing the list item count (done in prefWidth)
		if (scriptsMetadataSelector.getSkin() instanceof ComboBoxListViewSkin<?> skin) {
			skin.getPopupContent().prefWidth(Region.USE_COMPUTED_SIZE);
		}
		if (script != null) {
			scriptsMetadataSelector.getSelectionModel().select(script);
		} else {
			scriptsMetadataSelector.getSelectionModel().clearSelection();
			scriptsMetadataSelector.setValue(null);
			scriptsMetadataSelector.setPromptText("Select script");
		}
	}

	private void refreshExecutionStatus(@Nullable SgyFile file) {
		ScriptMetadata runningScript = file != null ? runningScripts.get(file) : null;
		if (runningScript != null) {
            disableAndShowProgress();
			scriptsMetadataSelector.getSelectionModel().select(runningScript);
		} else {
            enableAndHideProgress();
		}
	}

	private VBox createParameterInput(ScriptParameter param, String initialValue) {
		VBox paramBox = new VBox(Views.TOP_LABEL_SPACING);
		String labelText = param.getLabel(param.getRangeHint());
		Node inputNode = getInputNode(param, initialValue, labelText);
		inputNode.setUserData(param);
		if (param.type() != ScriptParameter.ParameterType.BOOLEAN
				&& param.type() != ScriptParameter.ParameterType.LINE_INDEX) {
			Label label = new Label(labelText);
			label.getStyleClass().addAll(Views.TOP_LABEL_STYLES);
			label.setPadding(Views.TOP_LABEL_INSETS);
			paramBox.getChildren().add(label);
		}
		paramBox.getChildren().add(inputNode);
		return paramBox;
	}

	private Node getInputNode(ScriptParameter param, String initialValue, String labelText) {
		return switch (param.type()) {
			case STRING -> createTextField(initialValue, param.displayName());
			case INTEGER -> createTextField(initialValue, "Enter integer value");
			case DOUBLE -> createTextField(initialValue, "Enter decimal value");
			case BOOLEAN -> createCheckBox(initialValue, labelText);
			case COLUMN_NAME -> createColumnSelector(param, initialValue);
			case LINE_INDEX -> new LineSelector(param, selectedFile, this::getChartLineIndex);
			case FILE_PATH -> createFilePathSelector(initialValue);
			case FOLDER_PATH -> createFolderPathSelector(initialValue);
			case ENUM -> createEnumSelector(param, initialValue);
			case ORIGINAL_PATH -> throw new IllegalStateException(
					"Parameter '" + param.name() + "' is resolved per file and has no input");
		};
	}

	private static TextField createTextField(String initialValue, String promptText) {
		TextField textField = new TextField(initialValue);
		textField.setPromptText(promptText);
		return textField;
	}

	private static CheckBox createCheckBox(String initialValue, String labelText) {
		CheckBox checkBox = new CheckBox();
		checkBox.setSelected(Boolean.parseBoolean(initialValue));
		checkBox.setText(labelText);
		return checkBox;
	}

	private ComboBox<String> createColumnSelector(ScriptParameter param, String initialValue) {
		ComboBox<String> columnSelector = new ComboBox<>();
		columnSelector.setPromptText("Select column");
		columnSelector.setMaxWidth(Double.MAX_VALUE);
		updateComboBoxIfChanged(columnSelector, getAvailableColumnsForFile(selectedFile), param, initialValue);
		return columnSelector;
	}

	private static ComboBox<String> createEnumSelector(ScriptParameter param, String initialValue) {
		ComboBox<String> selector = new ComboBox<>();
		selector.setMaxWidth(Double.MAX_VALUE);
		List<String> values = param.enumValues() != null ? param.enumValues() : List.of();
		selector.getItems().addAll(values);
		String selected = (!initialValue.isEmpty() && values.contains(initialValue))
				? initialValue
				: (!values.isEmpty() ? values.getFirst() : null);
		selector.setValue(selected);
		return selector;
	}

	private HBox createFilePathSelector(String initialValue) {
		HBox container = new HBox(Views.DEFAULT_SPACING);

		TextField pathField = new TextField(initialValue);
		pathField.setPromptText("Select file...");
		HBox.setHgrow(pathField, Priority.ALWAYS);

		Button selectButton = new Button("Select");
		selectButton.setOnAction(e -> {
			FileChooser fileChooser = new FileChooser();
			fileChooser.setTitle("Select File");
			fileChooser.setInitialDirectory(getParentFolder(pathField.getText()));
			File selectedFilePath = fileChooser.showOpenDialog(selectButton.getScene().getWindow());
			if (selectedFilePath != null) {
				pathField.setText(selectedFilePath.getAbsolutePath());
			}
		});

		container.getChildren().addAll(pathField, selectButton);
		return container;
	}

	private HBox createFolderPathSelector(String initialValue) {
		HBox container = new HBox(Views.DEFAULT_SPACING);

		String defaultFolderPath = initialValue;
		if (Strings.isNullOrEmpty(defaultFolderPath) && selectedFile != null && selectedFile.getFile() != null
				&& !DemoSurvey.isDemoFile(selectedFile.getFile())) {
			File parentDir = selectedFile.getFile().getParentFile();
			if (parentDir != null) {
				defaultFolderPath = parentDir.getAbsolutePath();
			}
		}

		TextField pathField = new TextField(defaultFolderPath);
		pathField.setPromptText("Select folder...");
		HBox.setHgrow(pathField, Priority.ALWAYS);

		Button selectButton = new Button("Select");
		selectButton.setOnAction(e -> {
			DirectoryChooser directoryChooser = new DirectoryChooser();
			directoryChooser.setTitle("Select Folder");
			String currentPath = pathField.getText();
			if (!Strings.isNullOrEmpty(currentPath)) {
				File initialDir = new File(currentPath);
				if (initialDir.exists() && initialDir.isDirectory()) {
					directoryChooser.setInitialDirectory(initialDir);
				}
			}
			File selectedDirectory = directoryChooser.showDialog(selectButton.getScene().getWindow());
			if (selectedDirectory != null) {
				pathField.setText(selectedDirectory.getAbsolutePath());
			}
		});

		container.getChildren().addAll(pathField, selectButton);
		return container;
	}

	@Nullable
	private static File getParentFolder(String filePath) {
		if (Strings.isNullOrEmpty(filePath)) {
			return null;
		}
		File folder = new File(filePath).getParentFile();
		return folder != null && folder.isDirectory() ? folder : null;
	}

	@Nullable
	private Integer getChartLineIndex() {
		Chart chart = model.getChart(selectedFile);
		return chart instanceof SensorLineChart sensorChart
				? sensorChart.getSelectedLineIndex()
				: null;
	}

	private Set<String> getAvailableColumnsForFile(@Nullable SgyFile file) {
		Chart chart = model.getChart(file);
		if (chart instanceof SensorLineChart sensorChart) {
			return new TreeSet<>(sensorChart.getSeriesNames());
		}
		return Set.of();
	}

	private void executeScript(@Nullable ScriptMetadata scriptMetadata, List<SgyFile> files) {
		if (scriptMetadata == null || files.isEmpty()) {
			log.error("No script selected for execution");
			return;
		}

		Map<String, String> parameters = extractScriptParams();
		preferences.setParamValues(scriptMetadata.filename(), parameters);
		try {
			scriptMetadata.validateParameters(parameters);
		} catch (ScriptValidationException e) {
			Dialogs.showError("Script Execution Error", e.getMessage());
			return;
		}

		for (SgyFile file : files) {
			runningScripts.put(file, scriptMetadata);
		}
		disableAndShowProgress();
		List<String> output = new ArrayList<>();
		Consumer<String> onOutput = line -> {
			output.add(line);
			// a cancelled embedded script keeps printing until it ends
			boolean isRunning = scriptMetadata.equals(runningScripts.get(files.getFirst()));
			if (isRunning && !line.isEmpty()) {
				status.showMessage(line, scriptMetadata.displayName());
			}
		};
		runOnFiles(scriptMetadata, files, parameters, onOutput)
				.whenComplete((result, e) -> Platform.runLater(() -> onRunFinished(scriptMetadata, files, output,
						e instanceof CompletionException ? e.getCause() : e)));
	}

	private CompletableFuture<Void> runOnFiles(ScriptMetadata metadata, List<SgyFile> files,
	                                           Map<String, String> parameters, Consumer<String> onOutput) {
		CompletableFuture<Void> run = CompletableFuture.completedFuture(null);
		for (SgyFile file : files) {
			Map<String, Object> fileParameters = new HashMap<>(parameters);
			fileParameters.put(ScriptParameter.SOURCE_PATH, Check.notNull(file.getFile()).getAbsolutePath());
			run = run.thenCompose(result -> scriptRunner.submit(metadata, fileParameters, onOutput));
		}
		return run;
	}

	private void onRunFinished(ScriptMetadata metadata, List<SgyFile> files, List<String> output,
	                           @Nullable Throwable error) {
		for (SgyFile file : files) {
			runningScripts.remove(file, metadata);
		}
		refreshExecutionStatus(selectedFile);
		switch (error) {
			case null -> status.showMessage("Script executed successfully.", metadata.displayName());
			case CancellationException e -> status.showMessage("Script cancelled.", metadata.displayName());
			case ScriptExecutionException e -> Dialogs.showError("Script Execution Error",
					e.getMessage() + System.lineSeparator() + getLastLines(output));
			default -> Dialogs.showError("Script Execution Error", error);
		}
	}

	private static String getLastLines(List<String> lines) {
		int start = Math.max(0, lines.size() - MAX_ERROR_OUTPUT_LINES);
		return String.join(System.lineSeparator(), lines.subList(start, lines.size()));
	}

	private Map<String, String> extractScriptParams() {
		Map<String, String> parameters = new HashMap<>();
		for (Node input : getParameterInputs()) {
			if (!(input.getUserData() instanceof ScriptParameter param)) {
				continue;
			}
			String value = extractValueFromNode(input);
			if (value != null) {
				parameters.put(param.name(), value);
			}
		}
		return parameters;
	}

	@Nullable
	private static String extractValueFromNode(Node node) {
		return switch (node) {
			case LineSelector lineSelector -> {
				Integer line = lineSelector.getSelectedLineIndex();
				yield line != null ? String.valueOf(line) : "";
			}
			case TextField textField -> textField.getText();
			case CheckBox checkBox -> String.valueOf(checkBox.isSelected());
			case ComboBox<?> comboBox -> {
				Object value = comboBox.getValue();
				yield value != null ? value.toString() : "";
			}
			case HBox hBox when hBox.getChildren().getFirst() instanceof TextField pathField -> pathField.getText();
			default -> "";
		};
	}

    @EventListener
    private void onFileSelected(FileSelectedEvent event) {
        Platform.runLater(() -> selectFile(event.getFile()));
    }

	@EventListener
	private void onSeriesSelected(SeriesSelectedEvent event) {
		SgyFile file = event.getFile();
		if (!Objects.equals(file, selectedFile)) {
			return;
		}
		if (isUpdatingColumns.get()) {
			return;
		}
		Platform.runLater(() -> refreshColumnSelectors(file));
	}

	private void refreshColumnSelectors(SgyFile file) {
		Set<String> availableColumns = getAvailableColumnsForFile(file);
		for (Node input : getParameterInputs()) {
			if (input instanceof ComboBox<?> comboBox
					&& comboBox.getUserData() instanceof ScriptParameter param
					&& param.type() == ScriptParameter.ParameterType.COLUMN_NAME) {
				updateComboBoxIfChanged((ComboBox<String>) comboBox, availableColumns, param, null);
			}
		}
	}

	private List<Node> getParameterInputs() {
		List<Node> inputs = new ArrayList<>();
		for (Node paramBox : parametersBox.getChildren()) {
			if (paramBox instanceof VBox vbox) {
				inputs.addAll(vbox.getChildren());
			}
		}
		return inputs;
	}

	@EventListener
	private void onChange(WhatChanged changed) {
		if (changed.isTraceCut()) {
			Platform.runLater(() -> refreshLineSelectors(selectedFile));
		}
	}

	private void refreshLineSelectors(@Nullable SgyFile file) {
		for (Node input : getParameterInputs()) {
			if (input instanceof LineSelector lineSelector) {
				lineSelector.setFile(file);
			}
		}
	}

	private void updateComboBoxIfChanged(ComboBox<String> comboBox, Set<String> availableColumns,
			ScriptParameter param, @Nullable String initialValue) {
		if (availableColumns.isEmpty()) {
			comboBox.setPromptText("No columns available");
			comboBox.setDisable(true);
			return;
		}
		comboBox.setDisable(false);
		Set<String> currentItems = new HashSet<>(comboBox.getItems());
		if (currentItems.equals(availableColumns)) {
			return;
		}
		isUpdatingColumns.set(true);
		String value = comboBox.getValue();
		String defaultValue = param.semantic() != null && selectedFile != null
				? param.getSemanticHeader(selectedFile)
				: param.defaultValue();
		comboBox.getItems().setAll(availableColumns);
		if (value != null && availableColumns.contains(value)) {
			comboBox.setValue(value);
		} else if (initialValue != null && availableColumns.contains(initialValue)) {
			comboBox.setValue(initialValue);
		} else if (!defaultValue.isEmpty() && availableColumns.contains(defaultValue)) {
			comboBox.setValue(defaultValue);
		} else {
			comboBox.setValue(null);
		}
		isUpdatingColumns.set(false);
	}
}
