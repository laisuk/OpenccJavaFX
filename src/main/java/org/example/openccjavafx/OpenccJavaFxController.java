package org.example.openccjavafx;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.control.ProgressBar;
import openccjava.DeTofu;
import openccjava.OfficeHelper;
import openccjava.OpenccConfig;
import openxmlhelper.EpubHelper;
import openxmlhelper.OpenDocumentHelper;
import openxmlhelper.OpenXmlHelper;
import org.example.openccjavafx.config.AppPreferences;
import org.example.openccjavafx.i18n.I18n;
import org.example.openccjavafx.i18n.UiLanguage;
import org.example.openccjavafx.theme.ThemeManager;
import org.example.openccjavafx.text.CjkDialogQuoteHelper;
import org.example.openccjavafx.text.DialogQuoteValidationResult;
import org.example.openccjavafx.ui.ConversionComboBoxHelper;
import org.example.openccjavafx.ui.DialogQuoteValidationDialog;
import org.example.openccjavafx.ui.EditorNavigationHelper;
import org.example.openccjavafx.ui.EditorFontHelper;
import org.example.openccjavafx.ui.FindReplaceHelper;
import org.example.openccjavafx.ui.GoToLineHelper;
import org.example.openccjavafx.ui.ValidationDialogAction;
import org.example.openccjavafx.ui.icon.AppIconGlyph;
import org.example.openccjavafx.ui.icon.SymbolIcon;
import org.fxmisc.richtext.CodeArea;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

import openccjava.OpenCC;
import org.fxmisc.richtext.LineNumberFactory;
import pdfboxhelper.PdfBoxHelper;
import pdfboxhelper.PdfReflowHelper;
//import org.fxmisc.richtext.LineNumberFactory;

public class OpenccJavaFxController {
    private static final Set<String> FILE_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".txt", ".xml", ".srt", ".ass", ".vtt", ".json", ".ttml2",
            ".csv", ".java", ".md", ".html", ".cs", ".py", ".cpp"
    ));
    private int currentSourceCode = 0; // 0=non-zho, 1=hant, 2=hans

    private static final List<String> TEXT_ENCODINGS = Arrays.asList(
            "UTF-8",
            "GB18030",
            "Big5",
            "Big5-HKSCS",
            "windows-31j",
            "UTF-16LE",
            "UTF-16BE",
            "UTF-32LE",
            "UTF-32BE"
    );

    private Charset currentTextCharset = StandardCharsets.UTF_8;

    @FXML
//    private TextArea textAreaSource;
    private CodeArea textAreaSource;
    @FXML
//    private TextArea textAreaDestination;
    private CodeArea textAreaDestination;
    @FXML
//    private TextArea textAreaPreview;
    private CodeArea textAreaPreview;
    @FXML
    private Parent findReplacePanel;
    @FXML
    private TextField findField;
    @FXML
    private TextField replaceField;
    @FXML
    private Label replaceLabel;
    @FXML
    private Button replaceButton;
    @FXML
    private Button replaceAllButton;
    @FXML
    private CheckBox matchCaseCheckBox;
    @FXML
    private CheckBox regexCheckBox;
    @FXML
    private Label findStatusLabel;
    @FXML
    private Parent goToLinePanel;
    @FXML
    private TextField lineNumberField;
    @FXML
    private Label goToLineStatusLabel;
    private CodeArea activeEditor;
    private CodeArea lastMatchEditor;
    private String lastSearchSignature;
    private int lastMatchStart = -1;
    private int lastMatchEnd = -1;
    @FXML
    private RadioButton rbS2t;
    @FXML
    private RadioButton rbT2s;
    @FXML
    private RadioButton rbManual;
    @FXML
    private RadioButton rbStd;
    @FXML
    private RadioButton rbZHTW;
    @FXML
    private RadioButton rbHK;
    @FXML
    private CheckBox cbZHTW;
    @FXML
    private CheckBox cbPunctuation;
    @FXML
    private CheckBox cbConvertFilename;
    @FXML
    private CheckBox cbAutoDetectCjkEncoding;
    @FXML
    private CheckBox cbLineNumber;
    @FXML
    private Label lblSource;
    @FXML
    private Label lblSourceCode;
    @FXML
    private Label lblDestination;
    @FXML
    private Label lblDestinationCode;
    @FXML
    private Label lblSourceCharCount;
    @FXML
    private Label lblOutputFolder;
    @FXML
    private Label lblStatus;
    @FXML
    private Label lblFilename;
    @FXML
    private Tab tabMain;
    @FXML
    private Tab tabBatch;
    @FXML
    private Tab tabDictionary;
    @FXML
    private DictionaryController dictionaryViewController;
    @FXML
    private Tab tabSettings;
    @FXML
    private Button btnOpenFile;
    @FXML
    private Button btnExit;
    @FXML
    private Button btnClearSource;
    @FXML
    private Button btnPaste;
    @FXML
    private Button btnClearDestination;
    @FXML
    private Button btnCopy;
    @FXML
    private ListView<String> listViewSource;
    @FXML
    private TextField textFieldPath;
    @FXML
    private ComboBox<ConfigItem> cbManual;
    @FXML
    private ComboBox<SaveTargetItem> cbSaveTarget;
    @FXML
    private ComboBox<String> cbEditorFont;
    @FXML
    private Spinner<Integer> spnFontSize;
    @FXML
    private Label lblSettings;
    @FXML
    private Label lblPdfOptions;
    @FXML
    private Label lblEditorOptions;
    @FXML
    private Label lblEditorFont;
    @FXML
    private Label lblFontSize;
    @FXML
    private Label lblBatchOptions;
    @FXML
    private Label lblTheme;
    @FXML
    private Label lblLanguage;
    @FXML
    private CheckBox cbAddPageHeader;
    @FXML
    private CheckBox cbCompactPdfText;
    @FXML
    private CheckBox cbAutoReflow;
    @FXML
    private Button btnRefresh;
    @FXML
    private Button btnNormCompat;
    @FXML
    private Button btnFixDialogQuotes;
    @FXML
    private Button btnValidateSourceDialogQuotes;
    @FXML
    private Button btnSaveAs;
    @FXML
    private Button btnDeTofu;
    @FXML
    private Button btnValidateDestinationDialogQuotes;
    @FXML
    private Button btnStart;
    @FXML
    private Button btnAdd;
    @FXML
    private Button btnRemove;
    @FXML
    private Button btnClearList;
    @FXML
    private Button btnPreviewSource;
    @FXML
    private Button btnSelectPath;
    @FXML
    private Button btnClearPreview;
    @FXML
    private RadioButton rbThemeSystem;
    @FXML
    private RadioButton rbThemeLight;
    @FXML
    private RadioButton rbThemeDark;
    @FXML
    private ToggleGroup themeGroup;
    @FXML
    private ComboBox<UiLanguage> cbLanguage;

    @FXML
    public void initialize() {
        String theme = AppPreferences.getSavedThemeMode();
        switch (theme) {
            case "dark":
                rbThemeDark.setSelected(true);
                break;
            case "light":
                rbThemeLight.setSelected(true);
                break;
            default:
                rbThemeSystem.setSelected(true);
                break;
        }
        applyCurrentTheme();

        themeGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;

            if (rbThemeDark.isSelected()) {
                AppPreferences.saveThemeModeDark();
            } else if (rbThemeLight.isSelected()) {
                AppPreferences.saveThemeModeLight();
            } else {
                AppPreferences.saveThemeModeSystem();
            }
            applyCurrentTheme();
        });

        UiLanguage saved = AppPreferences.loadLanguagePreference();
        I18n.setLocale(saved.getLocale());
        ConversionComboBoxHelper.refreshLabels();
        cbLanguage.getItems().setAll(UiLanguage.values());
        cbLanguage.setValue(saved);

        cbLanguage.setOnAction(event -> {
            UiLanguage selected = cbLanguage.getValue();
            if (selected != null) {
                I18n.setLocale(selected.getLocale());
                ConversionComboBoxHelper.refreshLabels();
                applyTexts();
                applyStatusHover();
                updateRuntimeStatus();
                AppPreferences.saveLanguagePreference(selected);
            }
        });

        applyTexts();
        updateRuntimeStatus();
        ConversionComboBoxHelper.setupManualCombo(cbManual);
        ConversionComboBoxHelper.setupSaveTargetCombo(cbSaveTarget);

        cbLineNumber.setSelected(AppPreferences.getShowLineNumber());
        applyLineNumber(textAreaSource, cbLineNumber.isSelected());
        applyLineNumber(textAreaDestination, cbLineNumber.isSelected());
        cbLineNumber.selectedProperty().addListener((obs, oldVal, newVal) -> {
            applyLineNumber(textAreaSource, newVal);
            applyLineNumber(textAreaDestination, newVal);
            AppPreferences.saveShowLineNumber(newVal);
        });

        cbConvertFilename.setSelected(AppPreferences.getConvertFilename());
        cbConvertFilename.selectedProperty().addListener((obs, oldVal, newVal) -> AppPreferences.saveConvertFilename(newVal));
        // Hover status display
        applyStatusHover();
        initEditorFontControls();
        initUiButtons();
        initEditorTools();
        initFilenameEncodingMenu();
        dictionaryViewController.connect(dictionaryService, converter -> openccInstance = converter);
    }

    private void applyCurrentTheme() {
        Scene scene = rbThemeSystem.getScene();
        if (scene == null) return;
        Parent root = scene.getRoot();
        boolean dark = ThemeManager.isEffectiveDarkMode();
        ThemeManager.applyTheme(root, dark);
        dictionaryViewController.refreshTheme();
    }

    private void applyLineNumber(CodeArea area, boolean enabled) {
        if (enabled) {
            area.setParagraphGraphicFactory(LineNumberFactory.get(area));
        } else {
            area.setParagraphGraphicFactory(null);
        }
    }

    private void applyTexts() {
        rbS2t.setText(I18n.get("config.s2t"));
        rbT2s.setText(I18n.get("config.t2s"));
        rbManual.setText(I18n.get("config.manual"));

        rbStd.setText(I18n.get("variant.general"));
        rbZHTW.setText(I18n.get("variant.tw"));
        rbHK.setText(I18n.get("variant.hk"));

        cbZHTW.setText(I18n.get("variant.regionalTerms"));
        cbPunctuation.setText(I18n.get("option.punctuation"));

        tabMain.setText(I18n.get("tab.main"));
        tabBatch.setText(I18n.get("tab.batch"));
        tabSettings.setText(I18n.get("tab.settings"));
        tabDictionary.setText(I18n.get("dict.title"));
        dictionaryViewController.refreshTexts();

        lblSource.setText(I18n.get("label.source"));
        lblDestination.setText(I18n.get("label.destination"));

        lblOpenFile.setText(I18n.get("button.openFile"));
        lblStart.setText(I18n.get("button.start"));
        lblExit.setText(I18n.get("button.exit"));
        btnNormCompat.getTooltip().setText(I18n.get("hint.normCompat"));
        btnFixDialogQuotes.getTooltip().setText(I18n.get("hint.fixDialogQuotes"));
        btnValidateSourceDialogQuotes.getTooltip().setText(I18n.get("hint.validateDialogQuotes"));
        btnDeTofu.getTooltip().setText(I18n.get("hint.deTofu"));
        btnValidateDestinationDialogQuotes.getTooltip().setText(I18n.get("hint.validateDialogQuotes"));
        lblOutputFolder.setText(I18n.get("label.outputFolder"));
        textFieldPath.setPromptText(I18n.get("textField.outputFolder.prompt"));

        // Settings
        lblSettings.setText(I18n.get("label.settings"));
        lblEditorOptions.setText(I18n.get("label.editorOptions"));
        cbLineNumber.setText(I18n.get("checkbox.showLineNumber"));
        lblEditorFont.setText(I18n.get("label.editorFont"));
        lblFontSize.setText(I18n.get("label.size"));
        lblPdfOptions.setText(I18n.get("label.pdfOptions"));
        cbAddPageHeader.setText(I18n.get("checkbox.pageHeader"));
        cbCompactPdfText.setText(I18n.get("checkbox.compactText"));
        cbAutoReflow.setText(I18n.get("checkbox.autoReflowText"));
        lblBatchOptions.setText(I18n.get("label.batchOptions"));
        cbConvertFilename.setText(I18n.get("checkbox.convertFilename"));
        cbAutoDetectCjkEncoding.setText(I18n.get("checkbox.autoDetectCjkEncoding"));
        lblTheme.setText(I18n.get("label.theme"));
        rbThemeSystem.setText(I18n.get("radio.theme.system"));
        rbThemeLight.setText(I18n.get("radio.theme.light"));
        rbThemeDark.setText(I18n.get("radio.theme.dark"));
        lblLanguage.setText(I18n.get("label.language"));
    }

    private void updateRuntimeStatus() {
        lblStatus.setText(I18n.format(
                "status.runtime",
                System.getProperty("java.version"),
                I18n.get("app.title")
        ));
    }

    private void applyStatusHover() {
        StatusHoverHelper.bind(cbPunctuation, lblStatus, I18n.get("hint.punctuation"));
        StatusHoverHelper.bind(btnOpenFile, lblStatus, I18n.get("hint.openFile"));
        StatusHoverHelper.bind(btnRefresh, lblStatus, I18n.get("hint.refreshPdf"));
        StatusHoverHelper.bind(btnFixDialogQuotes, lblStatus, I18n.get("hint.fixDialogQuotes"));
        StatusHoverHelper.bind(btnValidateSourceDialogQuotes, lblStatus, I18n.get("hint.validateDialogQuotes"));
        StatusHoverHelper.bind(btnClearSource, lblStatus, I18n.get("hint.clearSource"));
        StatusHoverHelper.bind(btnPaste, lblStatus, I18n.get("hint.paste"));
        StatusHoverHelper.bind(cbSaveTarget, lblStatus, I18n.get("hint.saveTarget"));
        StatusHoverHelper.bind(btnSaveAs, lblStatus, I18n.get("hint.saveAs"));
        StatusHoverHelper.bind(btnValidateDestinationDialogQuotes, lblStatus, I18n.get("hint.validateDialogQuotes"));
        StatusHoverHelper.bind(btnClearDestination, lblStatus, I18n.get("hint.clearDestination"));
        StatusHoverHelper.bind(btnCopy, lblStatus, I18n.get("hint.copy"));
        StatusHoverHelper.bind(lblPdfOptions, lblStatus, I18n.get("hint.pdfOptions"));
//        StatusHoverHelper.bind(lblFilename, lblStatus, lblFilename::getText);
        StatusHoverHelper.bind(
                lblFilename,
                lblStatus,
                () -> {
                    if (openFileName == null || openFileName.isEmpty()) {
                        return "";
                    }

                    File file = new File(openFileName);

                    return isTextFile(file)
                            ? openFileName + "  •  " + I18n.get("hint.reloadWithEncoding")
                            : openFileName;
                }
        );
        StatusHoverHelper.bind(btnAdd, lblStatus, I18n.get("hint.add"));
        StatusHoverHelper.bind(btnRemove, lblStatus, I18n.get("hint.remove"));
        StatusHoverHelper.bind(btnClearList, lblStatus, I18n.get("hint.clearList"));
        StatusHoverHelper.bind(btnPreviewSource, lblStatus, I18n.get("hint.previewSource"));
        StatusHoverHelper.bind(btnSelectPath, lblStatus, I18n.get("hint.selectPath"));
        StatusHoverHelper.bind(btnClearPreview, lblStatus, I18n.get("hint.clearPreview"));
        StatusHoverHelper.bind(btnStart, lblStatus, I18n.format("hint.start"));
        StatusHoverHelper.bind(btnExit, lblStatus, I18n.format("hint.exit"));
    }

    private void initEditorFontControls() {
        List<String> fonts = EditorFontHelper.getAvailableEditorFonts();
        String savedFontFamily = AppPreferences.getEditorFontFamily();
        String initialFontFamily = EditorFontHelper.resolveInitialEditorFontFamily(fonts, savedFontFamily);
        int savedFontSize = AppPreferences.getEditorFontSize();

        cbEditorFont.setItems(FXCollections.observableArrayList(fonts));
        cbEditorFont.setCellFactory(param -> EditorFontHelper.createFontListCell());
        cbEditorFont.setButtonCell(EditorFontHelper.createFontListCell());

        spnFontSize.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(10, 40, savedFontSize)
        );
        spnFontSize.setEditable(true);

        cbEditorFont.setValue(initialFontFamily);
        spnFontSize.getValueFactory().setValue(savedFontSize);

        cbEditorFont.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && !newValue.trim().isEmpty()) {
                AppPreferences.setEditorFontFamily(newValue);
            }
            applyEditorFontStyle();
        });

        spnFontSize.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null) {
                AppPreferences.setEditorFontSize(newValue);
            }
            applyEditorFontStyle();
        });

        applyEditorFontStyle();
    }

    private void applyEditorFontStyle() {
        String font = cbEditorFont.getValue();
        Integer sizeValue = spnFontSize.getValue();
        String finalStyle = EditorFontHelper.buildEditorFontStyle(
                font,
                sizeValue,
                AppPreferences.getEditorFontSize()
        );

        textAreaSource.setStyle(finalStyle);
        textAreaDestination.setStyle(finalStyle);
//        textAreaPreview.setStyle(finalStyle);
    }

    // Reload Opened File with Selected Encoding

    private void initFilenameEncodingMenu() {
        lblFilename.setCursor(javafx.scene.Cursor.HAND);

        lblFilename.setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }

            showFilenameEncodingMenu();
        });
    }

    private void showFilenameEncodingMenu() {
        if (openFileName == null || openFileName.isEmpty()) {
            return;
        }

        File file = new File(openFileName);

        // Encoding reload only makes sense for actual plain-text files.
        if (!isTextFile(file)) {
            lblStatus.setText("Encoding selection is available only for plain-text files.");
            return;
        }

        ContextMenu menu = new ContextMenu();

        if (ThemeManager.isEffectiveDarkMode()) {
            menu.getStyleClass().add("dark");
        }

        // Restore the automatically detected encoding.
        MenuItem autoDetectItem = new MenuItem("Auto-Detect");
        autoDetectItem.setOnAction(event -> reloadCurrentTextFile());
        menu.getItems().add(autoDetectItem);
        menu.getItems().add(new SeparatorMenuItem());

        ToggleGroup group = new ToggleGroup();

        for (String charsetName : TEXT_ENCODINGS) {
            Charset charset;

            try {
                charset = Charset.forName(charsetName);
            } catch (Exception ex) {
                continue;
            }

            RadioMenuItem item = new RadioMenuItem(
                    charsetName.equals("windows-31j") ? "Shift-JIS" : charsetName
            );
            item.setToggleGroup(group);
            item.setSelected(charset.equals(currentTextCharset));

            item.setOnAction(event -> {
                currentTextCharset = charset;
                reloadCurrentTextFile(charset);
            });

            menu.getItems().add(item);
        }

        menu.show(
                lblFilename,
                javafx.geometry.Side.BOTTOM,
                0,
                0
        );
    }

    private final Label lblOpenFile = new Label();
    private final Label lblStart = new Label();
    private final Label lblExit = new Label();

    private static final Color ACCENT = Color.web("#3b82f6");
    private static final Color MUTED = Color.GRAY;
//    private static final Color DANGER = Color.web("#ef4444");

    private void initUiButtons() {
        btnOpenFile.setGraphic(buildIconText(AppIconGlyph.OPEN_FILE, "button.openFile", 18, lblOpenFile));
        btnOpenFile.setText(null);

        btnStart.setGraphic(buildIconText(AppIconGlyph.PLAY, "button.start", 20, lblStart));
        btnStart.setText(null);

        HBox box = buildIconText(AppIconGlyph.POWER, "button.exit", 18, lblExit);
        box.getStyleClass().add("danger");
        btnExit.setGraphic(box);
//        btnExit.setGraphic(buildIconText(AppIconGlyph.POWER, "button.exit", 18, lblExit));
        btnExit.setText(null);

        // icon-only buttons unchanged
        btnRefresh.setGraphic(new SymbolIcon(AppIconGlyph.REFRESH, 20));
        btnNormCompat.setGraphic(new SymbolIcon(AppIconGlyph.BULLET_LEST_MIRRORED, 20));
        btnFixDialogQuotes.setGraphic(new SymbolIcon(AppIconGlyph.COMMENT, 20));
        btnValidateSourceDialogQuotes.setGraphic(new SymbolIcon(AppIconGlyph.CHECKBOX_COMPOSITE, 20));
        btnClearSource.setGraphic(new SymbolIcon(AppIconGlyph.DELETE, 20));
        btnPaste.setGraphic(new SymbolIcon(AppIconGlyph.PASTE, 22));
        btnClearDestination.setGraphic(new SymbolIcon(AppIconGlyph.DELETE, 20));
        btnCopy.setGraphic(new SymbolIcon(AppIconGlyph.COPY, 22));
        btnSaveAs.setGraphic(new SymbolIcon(AppIconGlyph.SAVE, 22));
        btnValidateDestinationDialogQuotes.setGraphic(new SymbolIcon(AppIconGlyph.CHECKBOX_COMPOSITE, 20));
        btnAdd.setGraphic(new SymbolIcon(AppIconGlyph.ADD_TO, 20));
        btnRemove.setGraphic(new SymbolIcon(AppIconGlyph.REMOVE_FROM, 20));
        btnClearList.setGraphic(new SymbolIcon(AppIconGlyph.DELETE, 20));
        btnPreviewSource.setGraphic(new SymbolIcon(AppIconGlyph.PREVIEW, 20));
        btnSelectPath.setGraphic(new SymbolIcon(AppIconGlyph.FOLDER_OPEN, 20));
        btnClearPreview.setGraphic(new SymbolIcon(AppIconGlyph.DELETE, 20));

        initTabIcon(tabMain, AppIconGlyph.SYNC, 18);
        initTabIcon(tabBatch, AppIconGlyph.MOVE_TO_FOLDER, 20);
        initTabIcon(tabDictionary, AppIconGlyph.DICTIONARY, 18);
        initTabIcon(tabSettings, AppIconGlyph.SETTINGS, 18);
    }

    private HBox buildIconText(AppIconGlyph glyph, String textKey, double size, Label textRef) {
        SymbolIcon icon = new SymbolIcon(glyph, size);

        textRef.setText(I18n.get(textKey));
        textRef.getStyleClass().add("button-text");

        HBox box = new HBox(icon, textRef);
        box.getStyleClass().add("button-content");

        return box;
    }

    private void initTabIcon(Tab tab, AppIconGlyph glyph, double size) {
        SymbolIcon icon = new SymbolIcon(glyph, size);
        tab.setGraphic(icon);

        icon.textFillProperty().bind(
                Bindings.when(tab.selectedProperty())
                        .then(ACCENT)
                        .otherwise(MUTED)
        );

        tab.selectedProperty().addListener((obs, o, selected) -> {
            icon.setScaleX(selected ? 1.1 : 1.0);
            icon.setScaleY(selected ? 1.1 : 1.0);
        });

        boolean selected = tab.isSelected();
        icon.setScaleX(selected ? 1.1 : 1.0);
        icon.setScaleY(selected ? 1.1 : 1.0);
    }

    private void initButtonIcon(Button btn, AppIconGlyph glyph, double size, Paint color) {
        SymbolIcon icon = new SymbolIcon(glyph, size);
        icon.setTextFill(color);
        btn.setGraphic(icon);
    }

    @FXML
    private void onPdfOptionsToggle() {
        boolean currentlyEnabled = !cbAddPageHeader.isDisable();
        boolean enable = !currentlyEnabled;

        setPdfOptionsEnabled(enable);

        lblStatus.setText(
                enable
                        ? I18n.get("status.pdfOptions.enabled")
                        : I18n.get("status.pdfOptions.disabled")
        );
    }

    @FXML
    private ProgressBar buildProgressBar;

    private void showProgressBarIndeterminate(String status) {
        lblStatus.setText(status);
        if (buildProgressBar != null) {
            buildProgressBar.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
            buildProgressBar.setVisible(true);
            buildProgressBar.setManaged(true);
        }
    }

    private void hideProgressBar(String status) {
        lblStatus.setText(status);
        if (buildProgressBar != null) {
            buildProgressBar.setVisible(false);
            buildProgressBar.setManaged(false);
        }
    }

    private boolean isOpenFileDisabled = false;
    private boolean isStartDisabled = false;
    private String openFileName;
    private final DictionaryService dictionaryService = new DictionaryService();
    private OpenCC openccInstance = dictionaryService.converter();

    @FXML
    protected void onBtnPasteClick() {
        String inputText = getClipboardTextFx();
        if ((inputText == null) || inputText.isEmpty()) {
            lblStatus.setText(I18n.get("status.paste.empty"));
        } else {
            textAreaSource.replaceText(inputText);
            openFileName = "";
            updateSourceInfo(OpenCC.zhoCheck(inputText));
            lblFilename.setText("");
            lblStatus.setText(I18n.get("status.paste"));
        }
    }

    private String getClipboardTextFx() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (clipboard.hasString()) {
            return clipboard.getString();
        } else {
            return "";
        }
    }

    @FXML
    protected void onBtnCopyClicked() {
        String text = textAreaDestination.getText();
        // null-safe + trim check
        if (text == null || text.trim().isEmpty()) {
            lblStatus.setText(I18n.get("status.copy.empty"));
            return;
        }

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        clipboard.setContent(content);

        lblStatus.setText(I18n.get("status.copy"));
    }

    // Helper method to get file extension
    private static String getFileExtension(String filename) {
        if (filename == null) return "";
        int dotIndex = filename.lastIndexOf('.');
        return (dotIndex >= 0 && dotIndex < filename.length() - 1)
                ? filename.substring(dotIndex).toLowerCase()
                : "";
    }

    private static Path replaceExtension(Path original, String newExtensionWithDot) {
        String fileName = original.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = (dot > 0) ? fileName.substring(0, dot) : fileName;
        return original.resolveSibling(base + newExtensionWithDot);
    }

    private static String buildConvertedFilename(String originalFilename, String config) {
        if (originalFilename == null || originalFilename.isEmpty()) return config;

        int dotIndex = originalFilename.lastIndexOf('.');
        String baseName = (dotIndex >= 0) ? originalFilename.substring(0, dotIndex) : originalFilename;
        String extension = (dotIndex >= 0) ? originalFilename.substring(dotIndex) : "";

        return baseName + "_" + config + extension;
    }

    public void onBtnExitClicked(MouseEvent mouseEvent) {
        final Node source = (Node) mouseEvent.getSource();
        final Stage stage = (Stage) source.getScene().getWindow();
        stage.close();
    }

    public void onBtnStartClicked() {
        // Main Conversion
        if (tabMain.isSelected()) {
            startMainConversion();
        }
        // batch Conversion
        if (tabBatch.isSelected()) {
            startBatchConversion();
        }
    }

    private void startMainConversion() {
        String fullText = textAreaSource.getText();
        if (fullText.isEmpty()) {
            lblStatus.setText(I18n.get("status.convert.empty"));
            return;
        }

        String inputText = textAreaSource.getSelectedText();
        boolean hasSelection = inputText != null && !inputText.isEmpty();

        if (!hasSelection) {
            inputText = fullText;
        }

        if (lblSourceCode.getText().isEmpty()) {
            updateSourceInfo(OpenCC.zhoCheck(fullText));
        }

        String config = getCurrentConfig();
        openccInstance.setConfig(config);

        long startTime = System.nanoTime();
        String convertedText = openccInstance.convert(inputText, cbPunctuation.isSelected());
        long endTime = System.nanoTime();

        long elapsedMillis = (endTime - startTime) / 1_000_000;

        textAreaDestination.replaceText(convertedText);

        if (rbManual.isSelected()) {
            String selectedCode = ConversionComboBoxHelper.getSelectedManualCode(cbManual);
            lblDestinationCode.setText(selectedCode != null ? selectedCode : config);
        } else {
            switch (currentSourceCode) {
                case 1: // source is Hant -> destination becomes Hans
                    lblDestinationCode.setText(I18n.get("lang.dest.hans"));
                    break;
                case 2: // source is Hans -> destination becomes Hant
                    lblDestinationCode.setText(I18n.get("lang.dest.hant"));
                    break;
                default:
                    lblDestinationCode.setText(I18n.get("lang.dest.non"));
                    break;
            }
        }

        lblStatus.setText(I18n.format(
                hasSelection ? "status.convert.selected" : "status.convert.full",
                elapsedMillis,
                config
        ));
    }

    private void startBatchConversion() {
        ObservableList<String> fileList = listViewSource.getItems();
        if (fileList.isEmpty()) {
            lblStatus.setText(I18n.get("status.batch.emptyFileList"));
            return;
        }

        String outputDirectory = textFieldPath.getText();
        Path outputDirectoryPath = Paths.get(outputDirectory);
        if (outputDirectory.isEmpty()) {
            textAreaPreview.appendText(I18n.get("preview.batch.outputDir.empty") + "\n");
            return;
        }
        if (!Files.isDirectory(outputDirectoryPath)) {
            textAreaPreview.appendText(
                    I18n.format("preview.batch.outputDir.notExist", outputDirectory) + "\n"
            );
            return;
        }

        // Prepare config once
        final String config = getCurrentConfig();
        final OpenCC batchConverter = dictionaryService.converter();
        batchConverter.setConfig(config);

        textAreaPreview.clear();
        lblStatus.setText(I18n.get("status.batch.running"));

        // Disable Start button while running (optional)
        btnStart.setDisable(true);

        // Snapshot the setting on the JavaFX thread before starting the batch.
        boolean autoDetectCjkEncoding = cbAutoDetectCjkEncoding.isSelected();
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                long startTime = System.currentTimeMillis();
                int counter = 0;

                for (String file : fileList) {
                    counter++;

                    String ext = getFileExtension(file).toLowerCase();   // e.g. ".pdf"
                    String extNoDot = ext.startsWith(".") ? ext.substring(1) : ext;  // "pdf"
                    File sourceFilePath = new File(file);

                    String outputFilename = buildConvertedFilename(sourceFilePath.getName(), config);
                    if (cbConvertFilename.isSelected()) {
                        outputFilename = batchConverter.convert(outputFilename);
                    }
                    Path outputFilePath = outputDirectoryPath.resolve(outputFilename);

                    try {
                        if (OfficeHelper.OFFICE_FORMATS.contains(extNoDot)) {
                            // Office
                            OfficeHelper.FileResult result = OfficeHelper.convert(
                                    sourceFilePath,
                                    outputFilePath.toFile(),
                                    extNoDot,
                                    batchConverter,
                                    cbPunctuation.isSelected(),
                                    true // Keep font
                            );

                            String statusText = result.success
                                    ? I18n.get("preview.batch.msg.done")
                                    : I18n.get("preview.batch.msg.skipped");

                            String msg = I18n.format(
                                    "preview.batch.office.done",
                                    counter,
                                    statusText,
                                    result.success ? outputFilePath : file,
                                    result.message
                            ) + "\n";

                            Platform.runLater(() -> textAreaPreview.appendText(msg));

                        } else if ("pdf".equals(extNoDot)) {
                            // PDF → extract + reflow + OpenCC → .txt
                            boolean autoReflow = cbAutoReflow.isSelected();
                            boolean addHeader = cbAddPageHeader.isSelected();
                            boolean compact = cbCompactPdfText.isSelected();

                            final int idx = counter;
                            Platform.runLater(() ->
                                    textAreaPreview.appendText(
                                            I18n.format("preview.batch.pdf.processing", idx) + "\n"
                                    ));

                            String raw = PdfBoxHelper.extractText(sourceFilePath, addHeader);

                            String reflowed = raw;
                            if (autoReflow) {
                                reflowed = PdfReflowHelper.reflowCjkParagraphs(raw, addHeader, compact);
                            }

                            String converted = batchConverter.convert(reflowed, cbPunctuation.isSelected());

                            String txtExt = ".txt";
                            Path txtOutputPath = replaceExtension(outputFilePath, txtExt);
                            Files.write(txtOutputPath, converted.getBytes(StandardCharsets.UTF_8));

//                            final int idx = counter;
                            final Path finalPath = txtOutputPath;
                            Platform.runLater(() ->
                                    textAreaPreview.appendText(
                                            I18n.format("preview.batch.done", idx, finalPath) + "\n"
                                    ));

                        } else if (FILE_EXTENSIONS.contains(ext)) {
                            // Plain text file
                            String contents = decodePlainText(
                                    Files.readAllBytes(sourceFilePath.toPath()), autoDetectCjkEncoding);
                            String convertedText = batchConverter.convert(contents, cbPunctuation.isSelected());
                            Files.write(outputFilePath, convertedText.getBytes(StandardCharsets.UTF_8));

                            final int idx = counter;
                            final Path finalPath = outputFilePath;
                            Platform.runLater(() ->
                                    textAreaPreview.appendText(
                                            I18n.format("preview.batch.done", idx, finalPath) + "\n"
                                    ));

                        } else {
                            final int idx = counter;
                            final String fileName = file;
                            Platform.runLater(() ->
                                    textAreaPreview.appendText(
                                            I18n.format("preview.batch.skipped.invalidFormat", idx, fileName) + "\n"
                                    ));
                        }
                    } catch (Exception e) {
                        final int idx = counter;
                        final String fileName = file;
                        final String err = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                                ? e.getMessage()
                                : e.getClass().getSimpleName();

                        Platform.runLater(() ->
                                textAreaPreview.appendText(
                                        I18n.format("preview.batch.skipped.error", idx, fileName, err) + "\n"
                                ));
                    }
                }

                long endTime = System.currentTimeMillis();
                long elapsed = endTime - startTime;

                Platform.runLater(() -> {
                    String time = String.format("%,d", elapsed);
                    textAreaPreview.appendText(I18n.format("preview.batch.completed", time) + "\n");
                    lblStatus.setText(I18n.format("status.batch.completed", time));
                    btnStart.setDisable(false);
                });

                return null;
            }
        };

        Thread t = new Thread(task, "batch-convert-thread");
        t.setDaemon(true);
        t.start();
    }


    private void updateSourceInfo(int textCode) {
        currentSourceCode = textCode;

        switch (textCode) {
            case 1:
                rbT2s.setSelected(true);
                lblSourceCode.setText(I18n.get("lang.source.hant"));
                break;
            case 2:
                rbS2t.setSelected(true);
                lblSourceCode.setText(I18n.get("lang.source.hans"));
                break;
            default:
                lblSourceCode.setText(I18n.get("lang.source.non"));
        }

        lblSourceCharCount.setText(I18n.format(
                "status.charCount",
                textAreaSource.getText().length()
        ));

        if (openFileName != null) {
            updateFilenameLabel();
            updateFilenameCursor();
            lblStatus.setText(openFileName);
        } else {
            openFileName = "";
            lblFilename.setText(openFileName);
        }
    }

    private void updateFilenameLabel() {
        if (openFileName == null || openFileName.isEmpty()) {
            lblFilename.setText("");
            return;
        }

        File file = new File(openFileName);

        if (isTextFile(file)) {
            lblFilename.setText(
                    file.getName() + "  [" + currentTextCharset.displayName() + "]"
            );
        } else {
            lblFilename.setText(file.getName());
        }
    }

    private void updateFilenameCursor() {
        if (openFileName == null || openFileName.isEmpty()) {
            lblFilename.setCursor(javafx.scene.Cursor.DEFAULT);
            return;
        }

        lblFilename.setCursor(
                isTextFile(new File(openFileName))
                        ? javafx.scene.Cursor.HAND
                        : javafx.scene.Cursor.DEFAULT
        );
    }

    private String getCurrentConfig() {
        return getCurrentConfigId().toCanonicalName();
    }

    private OpenccConfig getCurrentConfigId() {
        if (rbS2t.isSelected()) {
            if (rbStd.isSelected()) return OpenccConfig.S2T;
            if (rbHK.isSelected()) return cbZHTW.isSelected() ? OpenccConfig.S2HKP : OpenccConfig.S2HK;
            return cbZHTW.isSelected() ? OpenccConfig.S2TWP : OpenccConfig.S2TW;
        }

        if (rbT2s.isSelected()) {
            if (rbStd.isSelected()) return OpenccConfig.T2S;
            if (rbHK.isSelected()) return cbZHTW.isSelected() ? OpenccConfig.HK2SP : OpenccConfig.HK2S;
            return cbZHTW.isSelected() ? OpenccConfig.TW2SP : OpenccConfig.TW2S;
        }

        if (rbManual.isSelected()) {
            String code = ConversionComboBoxHelper.getSelectedManualCode(cbManual);
            OpenccConfig cfg = OpenccConfig.tryParse(code);
            if (cfg != null) return cfg;
        }
        return OpenccConfig.S2T; // fallback
    }

    public void onBtnOpenFileClicked() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("status.openFile.title"));

        // Safer initial directory (JavaFX can throw if invalid)
        File dir = new File(System.getProperty("user.home"));
        if (dir.isDirectory()) {
            fileChooser.setInitialDirectory(dir);
        }

        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.text"), "*.txt", "*.md", "*.csv"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.subtitle"), "*.srt", "*.vtt", "*.ass", "*.xml", "*.ttml2"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.word"), "*.docx", "*.odt"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.epub"), "*.epub"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.pdf"), "*.pdf"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.all"), "*.*")
        );

        // Use your window as owner (replace getStage() with your actual Stage getter)
        File selectedFile = fileChooser.showOpenDialog(getStage());
        if (selectedFile != null && selectedFile.isFile() && selectedFile.exists()) {
            startLoadFileTask(selectedFile);
        } else if (selectedFile != null) {
            lblStatus.setText(I18n.get("status.openFile.invalid"));
        }
    }

    // Example helper (use whatever you already have)
    private javafx.stage.Stage getStage() {
        return (javafx.stage.Stage) lblStatus.getScene().getWindow();
    }

    /**
     * Loads a text / PDF / DOCX / ODT file in a background thread.
     * <p>
     * UI behavior:
     * - Shows an indeterminate progress bar immediately.
     * - Performs file I/O, PDF extraction, and reflow off the JavaFX UI thread.
     * - When done, updates UI components back on the FX thread (via succeeded()).
     * - Ensures the UI stays responsive and progress bar animation remains visible.
     */
    private void startLoadFileTask(File file) {
        // Show progress bar immediately (UI thread)
        showProgressBarIndeterminate(I18n.format("status.loadFile", getFileExtension(file.toString())));

        Task<String> task = new Task<>() {

            // These values are passed to succeeded() after background work finishes
            private boolean enablePdfOptions;
            private String statusAfter;

            @Override
            protected String call() throws Exception {
                // Heavy work runs here in a background thread
//                String fileNameLower = file.getName().toLowerCase(Locale.ROOT);
//                String path = file.getAbsolutePath();

                // -------- PDF Handling --------
                if (PdfBoxHelper.isPdf(file)) {
                    enablePdfOptions = true;

                    boolean autoReflow = cbAutoReflow.isSelected();
                    boolean addHeader = cbAddPageHeader.isSelected();
                    boolean compact = cbCompactPdfText.isSelected();

                    // Extract PDF text (with or without headers)
                    String raw = addHeader
                            ? PdfBoxHelper.extractTextWithHeaders(file)
                            : PdfBoxHelper.extractText(file);

                    // Optional CJK paragraph reflow
                    String finalText = raw;
                    if (autoReflow) {
                        finalText = PdfReflowHelper.reflowCjkParagraphs(raw, addHeader, compact);
                    }

//                    statusAfter = String.format("PDF loaded %s: %s", autoReflow ? "(Auto-Reflow)" : "", file);
                    statusAfter = I18n.format("status.loadFile.pdf", autoReflow ? I18n.get("status.autoReflow") : "", file);
                    return finalText;
                }

                // -------- DOCX Handling --------
//                if (fileNameLower.endsWith(".docx")) {
                if (OpenXmlHelper.isDocx(file)) {
                    enablePdfOptions = false;

                    // IMPORTANT: DOCX is a ZIP container — must extract via OpenXml helper
                    // includePartHeadings=false, normalizeNewlines=true is usually best for UI
                    String text = OpenXmlHelper.extractDocxAllText(
                            file.getAbsolutePath(),
                            false,  // includePartHeadings
                            true    // normalizeNewlines
                    );

                    statusAfter = I18n.format("status.loadFile.docx", file);
                    return text;
                }

                // -------- ODT Handling (optional, if you have it) --------
//                if (fileNameLower.endsWith(".odt")) {
                if (OpenXmlHelper.isOdt(file)) {
                    enablePdfOptions = false;

                    // If your ODT extractor is also in OpenXmlHelper, call it here.
                    // Otherwise, replace with your actual helper.
                    String text = OpenDocumentHelper.extractOdtAllText(file);

                    statusAfter = I18n.format("status.loadFile.odt", file);
                    return text;
                }

                // -------- ODT Handling (optional, if you have it) --------
                if (EpubHelper.isEpub(file)) {
                    enablePdfOptions = false;

                    String text = EpubHelper.extractEpubAllText(file.getAbsolutePath(),
                            false,
                            true,
                            true);

                    statusAfter = I18n.format("status.loadFile.epub", file);
                    return text;
                }

                // -------- Plain Text Handling --------
                enablePdfOptions = false;

                byte[] bytes = Files.readAllBytes(file.toPath());

                CjkEncodingDetector.Result detected =
                        CjkEncodingDetector.detect(bytes);

                currentTextCharset = toCharset(detected.getEncoding());

                String content = decodeText(bytes, currentTextCharset);

                // Remove decoded BOM.
                if (content.startsWith("\uFEFF")) {
                    content = content.substring(1);
                }

                statusAfter = I18n.format("status.loadFile.txt", file);
                return content;
            }

            @Override
            protected void succeeded() {
                // Now running back on the JavaFX UI thread
                try {
                    String text = get(); // get result from call()

                    // Enable or disable PDF controls depending on file type
                    setPdfOptionsEnabled(enablePdfOptions);

                    // Update UI content
                    textAreaSource.replaceText(text);
                    openFileName = file.toString();
                    updateSourceInfo(OpenCC.zhoCheck(text));

                    // Hide progress bar and set final status
                    hideProgressBar(statusAfter);

                } catch (Exception ex) {
                    failed(); // fallback to error handler
                }
            }

            @Override
            protected void failed() {
                // Runs on FX thread if background execution failed
                Throwable ex = getException();
                hideProgressBar("Error reading file.");

                lblStatus.setText("Error reading file: " +
                        (ex != null ? ex.getMessage() : "Unknown error"));
            }
        };

        // Start background thread
        Thread t = new Thread(task);
        t.setDaemon(true); // allow JVM to exit cleanly
        t.start();
    }

    private String readTextFile(File file, Charset charset) throws IOException {
        return decodeText(Files.readAllBytes(file.toPath()), charset);
    }

    static String decodePlainText(byte[] bytes, boolean autoDetectCjkEncoding) {
        Charset charset = autoDetectCjkEncoding
                ? toCharset(CjkEncodingDetector.detect(bytes).getEncoding())
                : StandardCharsets.UTF_8;
        return decodeText(bytes, charset);
    }

    private static String decodeText(byte[] bytes, Charset charset) {
        String content = new String(bytes, charset);

        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }

        return content;
    }

    private static Charset toCharset(
            CjkEncodingDetector.EncodingKind encoding) {

        return switch (encoding) {
//            case ASCII, UTF8, UTF8_BOM -> StandardCharsets.UTF_8;
            case UTF16_LE, UTF16_LE_BOM -> StandardCharsets.UTF_16LE;
            case UTF16_BE, UTF16_BE_BOM -> StandardCharsets.UTF_16BE;
            case UTF32_LE_BOM -> Charset.forName("UTF-32LE");
            case UTF32_BE_BOM -> Charset.forName("UTF-32BE");
            case BIG5 -> Charset.forName("Big5");
            case GB18030 -> Charset.forName("GB18030");
            case SHIFT_JIS -> Charset.forName("windows-31j");
            default -> StandardCharsets.UTF_8;
        };
    }

    private static final int MAX_LOGICAL_LINE_LENGTH = 10_000;

    private static boolean hasOversizedLogicalLine(String text) {
        int lineLength = 0;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            if (c == '\r' || c == '\n') {
                lineLength = 0;
            } else if (++lineLength > MAX_LOGICAL_LINE_LENGTH) {
                return true;
            }
        }

        return false;
    }

    private void reloadCurrentTextFile() {
        reloadCurrentTextFile(null);
    }

    private void reloadCurrentTextFile(Charset charset) {
        if (openFileName == null || openFileName.isEmpty()) {
            return;
        }

        File file = new File(openFileName);

        if (!file.isFile() || !isTextFile(file)) {
            lblStatus.setText("Current file cannot be reloaded with a text encoding.");
            return;
        }

        showProgressBarIndeterminate(
                charset == null
                        ? "Auto-detecting text encoding..."
                        : "Reloading as " + charset.displayName() + "..."
        );

        Task<String> task = new Task<>() {
            private Charset effectiveCharset;

            @Override
            protected String call() throws Exception {
                String result;

                if (charset == null) {
                    byte[] bytes = Files.readAllBytes(file.toPath());

                    CjkEncodingDetector.Result detected =
                            CjkEncodingDetector.detect(bytes);

                    effectiveCharset = toCharset(detected.getEncoding());
                    result = decodeText(bytes, effectiveCharset);
                } else {
                    effectiveCharset = charset;
                    result = readTextFile(file, effectiveCharset);
                }

                // Protect RichTextFX from pathological logical lines.
                if ((effectiveCharset.name().startsWith("UTF-16")
                        || effectiveCharset.name().startsWith("UTF-32"))
                        && hasOversizedLogicalLine(result)) {
                    throw new IOException(String.format(
                            "The file decoded with %s contains a line longer than %,d characters "
                                    + "and cannot be displayed safely.",
                            effectiveCharset.displayName(),
                            MAX_LOGICAL_LINE_LENGTH
                    ));
                }

                return result;
            }

            @Override
            protected void succeeded() {
                try {
                    String text = get();

                    // Update only after the reload succeeds.
                    currentTextCharset = effectiveCharset;

                    textAreaSource.replaceText(text);
                    updateSourceInfo(OpenCC.zhoCheck(text));

                    hideProgressBar(
                            "Reloaded " + file.getName()
                                    + " as " + effectiveCharset.displayName()
                    );
                } catch (Exception ex) {
                    failed();
                }
            }

            @Override
            protected void failed() {
                Throwable ex = getException();

                String charsetName = effectiveCharset != null
                        ? effectiveCharset.displayName()
                        : "Auto-Detect";

                hideProgressBar(
                        "Failed to reload " + file.getName()
                                + " as " + charsetName
                );

                if (ex != null && ex.getMessage() != null) {
                    lblStatus.setText(ex.getMessage());
                }
            }
        };

        Thread thread = new Thread(task, "text-file-reload-thread");
        thread.setDaemon(true);
        thread.start();
    }

    public void onSourceTextChanged() {
        lblSourceCharCount.setText(I18n.format(
                "status.charCount",
                textAreaSource.getText().length()
        ));
    }

    public void onRbStdClicked() {
//        cbZHTW.setSelected(false);
        cbZHTW.setDisable(rbStd.isSelected());
    }

    public void onRbZhtwClicked() {
//        cbZHTW.setSelected(true);
        cbZHTW.setDisable(false);
    }

    public void onRbHkClicked() {
//        cbZHTW.setSelected(true);
        cbZHTW.setDisable(false);
    }

    public void onTabMainSelectionChanged() {
        if (!tabMain.isSelected()) {
            return;
        }
        if (isOpenFileDisabled) {
            btnOpenFile.setDisable(false);
            isOpenFileDisabled = false;
        }
        if (isStartDisabled) {
            btnStart.setDisable(false);
            isStartDisabled = false;
        }
        // Main tab
        if (lblFilename != null) {
            lblFilename.setVisible(true);
        }
    }

    public void onTabBatchSelectionChanged() {
        if (!tabBatch.isSelected()) {
            return;
        }
        btnOpenFile.setDisable(true);
        isOpenFileDisabled = true;
        if (isStartDisabled) {
            btnStart.setDisable(false);
            isStartDisabled = false;
        }
        lblFilename.setVisible(false);
    }

    public void onTabDictionarySelectionChanged() {
        if (!tabDictionary.isSelected()) {
            return;
        }
        btnOpenFile.setDisable(true);
        isOpenFileDisabled = true;
        btnStart.setDisable(true);
        isStartDisabled = true;
        lblFilename.setVisible(false);
    }

    public void onTabSettingsSelectionChanged() {
        if (!tabSettings.isSelected()) {
            return;
        }
        btnOpenFile.setDisable(true);
        isOpenFileDisabled = true;
        btnStart.setDisable(true);
        isStartDisabled = true;
        lblFilename.setVisible(false);
    }

    public void onBtnAddClicked() {
        ObservableList<String> currentFileList = listViewSource.getItems();

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("status.add.title"));
        fileChooser.setInitialDirectory(new File("."));
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(I18n.get("status.add.filter.text"), "*.txt"),
                new FileChooser.ExtensionFilter(I18n.get("status.add.filter.subtitle"), Arrays.asList("*.srt", "*.vtt", "*.ass", "*.xml", "*.ttml2")),
                new FileChooser.ExtensionFilter(I18n.get("status.add.filter.office"), Arrays.asList("*.docx", "*.xlsx", "*.pptx", "*.odt", "*.ods", "*.odp", "*.epub")),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.pdf"), "*.pdf"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.all"), "*.*")
        );

        List<File> selectedFiles = fileChooser.showOpenMultipleDialog(null);
        if (selectedFiles != null) {
            int count = 0;

            for (File file : selectedFiles) {
                String path = file.getAbsolutePath();
                if (!currentFileList.contains(path)) {
                    currentFileList.add(path);
                    count++;
                }
            }
            // --- Sort: non-PDF first, PDF last ---
            List<String> pdfList = new ArrayList<>();
            List<String> otherList = new ArrayList<>();

            for (String path : currentFileList) {
                if (getFileExtension(path).equals(".pdf")) {
                    pdfList.add(path);
                } else {
                    otherList.add(path);
                }
            }
            // Sort only non-PDF files alphabetically
            Collections.sort(otherList);
            // Merge back: others first, then PDFs
            ObservableList<String> merged = FXCollections.observableArrayList();
            merged.addAll(otherList);
            merged.addAll(pdfList);

            listViewSource.setItems(merged);
            lblStatus.setText(I18n.format("status.add.added", count));
        }
    }

    public void onBtnRemoveClicked() {
        ObservableList<String> currentFileList = listViewSource.getItems();
        String selectedItem = listViewSource.getSelectionModel().getSelectedItem();
        if (selectedItem != null) {
            currentFileList.remove(selectedItem);
            lblStatus.setText(I18n.format("status.remove.removed", selectedItem));
        }
        listViewSource.setItems(currentFileList);
    }

    public void onBtnClearListClicked() {
        ObservableList<String> currentFileList = listViewSource.getItems();
        currentFileList.clear();
        listViewSource.setItems(currentFileList);
        lblStatus.setText(I18n.get("status.clearList"));
    }

    public void onBtnPreviewSourceClicked() {
        String selectedItem = listViewSource.getSelectionModel().getSelectedItem();
        if (selectedItem != null) {
            File file = new File(selectedItem);
            String fileExtension = getFileExtension(file.getName());
            if (file.isFile() && FILE_EXTENSIONS.contains(fileExtension.toLowerCase())) {
                try {
                    byte[] bytes = Files.readAllBytes(file.toPath());
                    String content = decodePlainText(bytes, cbAutoDetectCjkEncoding.isSelected());
                    textAreaPreview.replaceText(content);
                    lblStatus.setText(I18n.format("status.previewSource.success", selectedItem));
                } catch (IOException e) {
                    textAreaPreview.replaceText(I18n.format("status.previewSource.readError", e.getMessage()));
                }
            } else {
                textAreaPreview.replaceText(I18n.format("status.previewSource.invalidTextFile", getFileExtension(file.getName())));
            }
        }
    }

    public void onBtnSelectPathClicked() {
        DirectoryChooser directoryChooser = new DirectoryChooser();
        directoryChooser.setTitle(I18n.get("status.selectPath.title"));
        directoryChooser.setInitialDirectory(new File("."));
        File selectedDirectory = directoryChooser.showDialog(null);
        if (selectedDirectory != null) {
            textFieldPath.setText(selectedDirectory.getAbsolutePath());
            lblStatus.setText(I18n.format("status.selectPath.selected", selectedDirectory));
        }
    }

    public void onBtnClearPreviewClicked() {
        textAreaPreview.clear();
        textAreaPreview.getUndoManager().forgetHistory();
        lblStatus.setText(I18n.get("status.clearPreview"));
    }

    @FXML
    public void onBtnSaveAsClicked() {
        String key = ConversionComboBoxHelper.getSelectedSaveTargetKey(cbSaveTarget);
        String targetLabel = ConversionComboBoxHelper.getSelectedSaveTargetLabel(cbSaveTarget);

        if (key == null) {
            lblStatus.setText(I18n.get("status.save.target.notSelected"));
            return;
        }

        String content;
        String suggestedName;

        switch (key) {
            case "source":
                content = textAreaSource.getText();
                suggestedName = "Source.txt";
                break;

            case "destination":
                content = textAreaDestination.getText();
                suggestedName = "Destination.txt";
                break;

            default:
                lblStatus.setText(I18n.get("status.save.unknownTarget"));
                return;
        }

        if (content == null || content.isEmpty()) {
            lblStatus.setText(I18n.format("status.save.empty", targetLabel));
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("dialog.save.title"));
        fileChooser.setInitialDirectory(new File("."));
        fileChooser.setInitialFileName(suggestedName);

        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(I18n.get("status.add.filter.text"), "*.txt"),
                new FileChooser.ExtensionFilter(I18n.get("status.add.filter.subtitle"),
                        "*.srt", "*.vtt", "*.ass", "*.xml", "*.ttml2"),
                new FileChooser.ExtensionFilter(I18n.get("status.openFile.filter.all"), "*.*")
        );

        File selectedFile = fileChooser.showSaveDialog(null);

        if (selectedFile != null) {
            try {
                Files.write(selectedFile.toPath(), content.getBytes(StandardCharsets.UTF_8));

                lblStatus.setText(
                        I18n.format("status.save.success",
                                targetLabel,
                                selectedFile.getAbsolutePath())
                );

            } catch (Exception e) {
                lblStatus.setText(
                        I18n.format("status.save.error",
                                targetLabel,
                                selectedFile.getAbsolutePath())
                );
            }
        }
    }

    private void setPdfOptionsEnabled(boolean enabled) {
        cbAddPageHeader.setDisable(!enabled);
        cbCompactPdfText.setDisable(!enabled);
        cbAutoReflow.setDisable(!enabled);
    }

    public void onTaSourceDragOver(DragEvent dragEvent) {
        Dragboard dragboard = dragEvent.getDragboard();
        if (dragEvent.getGestureSource() != textAreaSource &&
                (dragboard.hasFiles() || dragboard.hasString())) {
            dragEvent.acceptTransferModes(TransferMode.COPY);
        }
        dragEvent.consume();
    }

    public void onTaDragDropped(DragEvent dragEvent) {
        Dragboard dragboard = dragEvent.getDragboard();
        boolean success = false;

        if (dragboard.hasFiles()) {
            File file = dragboard.getFiles().get(0);

            if (isPdfFile(file)
                    || OpenXmlHelper.isDocx(file)
                    || OpenXmlHelper.isOdt(file)
                    || EpubHelper.isEpub(file)
                    || isTextFile(file)) {

                startLoadFileTask(file);
                success = true;
            } else {
                textAreaSource.replaceText(
                        I18n.get("status.dnd.textArea.invalidTextFile")
                );
            }

        } else if (dragboard.hasString()) {
            // User dragged in plain text.
            String text = dragboard.getString();

            // Remove BOM if present, just in case.
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }

            textAreaSource.replaceText(text);
            openFileName = I18n.get("status.dnd.textArea.droppedText");
            updateSourceInfo(OpenCC.zhoCheck(text));
            success = true;
        }

        dragEvent.setDropCompleted(success);
        dragEvent.consume();
    }

    private boolean isTextFile(File file) {
        String fileExtension = getFileExtension(file.getName());
        return file.isFile() && FILE_EXTENSIONS.contains(fileExtension.toLowerCase(Locale.ROOT));
    }

    private boolean isOfficeFile(File file) {
        String fileExtension = getFileExtension(file.getName());
        return file.isFile() && OfficeHelper.OFFICE_FORMATS.contains(fileExtension.toLowerCase(Locale.ROOT).substring(1));
    }

    private static boolean isPdfFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase();
        return name.endsWith(".pdf");
    }


    public void onLivSourceDragOver(DragEvent dragEvent) {
        if (dragEvent.getGestureSource() != listViewSource && dragEvent.getDragboard().hasFiles()) {
            dragEvent.acceptTransferModes(TransferMode.COPY);
        }
        dragEvent.consume();
    }

    public void onLvDragDropped(DragEvent dragEvent) {
        Dragboard dragboard = dragEvent.getDragboard();
        boolean success = false;
        if (dragboard.hasFiles()) {
            ObservableList<String> fileList = listViewSource.getItems();
            List<File> files = dragboard.getFiles();
            int count = 0;
            for (File file : files) {
                if ((isTextFile(file) || isOfficeFile(file) || isPdfFile(file)) && !fileList.contains(file.getAbsolutePath())) {
                    fileList.add(file.getAbsolutePath());
                    count++;
                    success = true;
                }
            }
            FXCollections.sort(fileList, null);
            listViewSource.setItems(fileList);
            lblStatus.setText(I18n.format("status.dnd.listBox.added", count));
        }
        dragEvent.setDropCompleted(success);
        dragEvent.consume();
    }

    public void onBthRefreshClicked() {
        String sourceText = textAreaSource.getText();
        if (sourceText == null || sourceText.trim().isEmpty()) {
            lblStatus.setText(I18n.get("status.reflow.empty"));
            return;
        }

        // 根據 PDF Options checkbox 做 reflow 行為
        boolean addHeader = cbAddPageHeader.isSelected();
        boolean compact = cbCompactPdfText.isSelected();

        // 用你嘅 Java 版 Reflow helper
        String reflowed = PdfReflowHelper.reflowCjkParagraphs(sourceText, addHeader, compact);

        // 回寫到 Source textbox
        textAreaSource.replaceText(reflowed);

        // 更新 Source info（字數 / 語種等）
        updateSourceInfo(OpenCC.zhoCheck(reflowed));

        lblStatus.setText(I18n.get("status.reflow"));
    }

    @FXML
    private void onFixDialogQuotes() {
        String source = textAreaSource.getText();
        if (source == null || source.isEmpty()) {
            lblStatus.setText(I18n.get("status.dialogQuote.sourceEmpty"));
            return;
        }

        String normalized = CjkDialogQuoteHelper.normalizeDialogQuotes(source, true);
        if (source.equals(normalized)) {
            lblStatus.setText(I18n.get("status.dialogQuote.noNormalizationNeeded"));
            return;
        }

        textAreaDestination.replaceText(normalized);
        updateSourceInfo(OpenCC.zhoCheck(normalized));
        lblDestinationCode.setText(lblSourceCode.getText());
        lblStatus.setText(I18n.get("status.dialogQuote.normalized"));
    }

    @FXML
    private void onNormalizeCompat() {
        String source = textAreaSource.getText();
        if (source == null || source.isEmpty()) {
            lblStatus.setText(I18n.get("status.normCompat.sourceEmpty"));
            return;
        }

        String normalized = openccInstance.normalizeCompatExtended(source);
        if (source.equals(normalized)) {
            lblStatus.setText(I18n.get("status.normCompat.noNormalizationNeeded"));
            return;
        }

        textAreaSource.replaceText(normalized);
        updateSourceInfo(OpenCC.zhoCheck(normalized));
        lblStatus.setText(I18n.get("status.normCompat.normalized"));
    }

    @FXML
    private void onValidateSourceDialogQuotes() {
        validateDialogQuotes(textAreaSource);
    }

    @FXML
    private void onDeTofu() {
        String source = textAreaDestination.getText();
        if (source == null || source.isEmpty()) {
            lblStatus.setText(I18n.get("status.deTofu.sourceEmpty"));
            return;
        }

        String normalized = openccInstance.deTofu(source, DeTofu.Level.ExtB);
        if (source.equals(normalized)) {
            lblStatus.setText(I18n.get("status.deTofu.noDeTofuNeeded"));
            return;
        }

        textAreaDestination.replaceText(normalized);
        lblStatus.setText(I18n.get("status.deTofu.completed"));
    }

    @FXML
    private void onValidateDestinationDialogQuotes() {
        validateDialogQuotes(textAreaDestination);
    }

    private void validateDialogQuotes(CodeArea validatedEditor) {
        DialogQuoteValidationResult result = CjkDialogQuoteHelper.validateDialogQuotes(
                validatedEditor.getText());
        ValidationDialogAction action = DialogQuoteValidationDialog.show(
                lblStatus.getScene().getWindow(), result);

        lblStatus.setText(result.isValid()
                ? I18n.get("status.dialogQuote.validationPassed")
                : I18n.format("status.dialogQuote.suspiciousLines",
                result.suspiciousLines().size()));

        if (action != ValidationDialogAction.GO_TO_FIRST_ISSUE) {
            return;
        }

        result.firstIssue().ifPresent(issue -> {
            tabMain.getTabPane().getSelectionModel().select(tabMain);
            hideFindReplace(false);
            hideGoToLine(false);
            setActiveEditor(validatedEditor);
            Platform.runLater(() ->
                    EditorNavigationHelper.goToLine(validatedEditor, issue.lineNumber(), true));
        });
    }

    public void onCbManualClicked() {
        rbManual.setSelected(true);
    }

    public void onBthClearSourceClicked() {
        textAreaSource.clear();
        textAreaSource.getUndoManager().forgetHistory();
        openFileName = "";
        lblFilename.setText("");
        lblSourceCode.setText("");
        lblSourceCharCount.setText("");
        lblStatus.setText(I18n.get("status.clearSource"));
    }

    public void onBthClearDestinationClicked() {
        textAreaDestination.clear();
        textAreaDestination.getUndoManager().forgetHistory();
        lblDestinationCode.setText("");
        lblStatus.setText(I18n.get("status.clearDestination"));
    }

    private void initEditorTools() {
        activeEditor = textAreaSource;
        textAreaPreview.setEditable(false);

        textAreaSource.focusedProperty().addListener((obs, oldValue, focused) -> {
            if (focused) setActiveEditor(textAreaSource);
        });
        textAreaDestination.focusedProperty().addListener((obs, oldValue, focused) -> {
            if (focused) setActiveEditor(textAreaDestination);
        });
        findField.textProperty().addListener((obs, oldValue, newValue) -> clearFindError());
        regexCheckBox.selectedProperty().addListener((obs, oldValue, newValue) -> clearFindError());
        matchCaseCheckBox.selectedProperty().addListener((obs, oldValue, newValue) -> clearFindError());
        lineNumberField.textProperty().addListener((obs, oldValue, newValue) -> clearGoToLineError());

        Platform.runLater(() -> {
            Scene scene = textAreaSource.getScene();
            if (scene != null) scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleEditorShortcut);
        });
        updateReplacementControls();
    }

    private void handleEditorShortcut(KeyEvent event) {
        if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
            openFindReplace(false);
            event.consume();
        } else if (event.isShortcutDown() && event.getCode() == KeyCode.H) {
            openFindReplace(true);
            event.consume();
        } else if (event.isShortcutDown() && event.getCode() == KeyCode.G) {
            openGoToLine();
            event.consume();
        } else if (event.getCode() == KeyCode.ESCAPE && findReplacePanel.isVisible()) {
            closeFindReplace();
            event.consume();
        } else if (event.getCode() == KeyCode.ESCAPE && goToLinePanel.isVisible()) {
            closeGoToLine();
            event.consume();
        }
    }

    private void setActiveEditor(CodeArea editor) {
        activeEditor = editor;
        clearLastMatch();
        updateReplacementControls();
    }

    private void openFindReplace(boolean showReplace) {
        hideGoToLine(false);
        tabMain.getTabPane().getSelectionModel().select(tabMain);
        findReplacePanel.setVisible(true);
        findReplacePanel.setManaged(true);
        setReplaceModeVisible(showReplace);
        updateReplacementControls();
        findStatusLabel.setText("");

        IndexRange selection = activeEditor.getSelection();
        if (selection.getLength() > 0) {
            String selected = activeEditor.getSelectedText();
            if (selected.length() <= 200 && !selected.contains("\n") && !selected.contains("\r")) {
                findField.setText(selected);
            }
        }
        Platform.runLater(() -> {
            findField.requestFocus();
            findField.selectAll();
        });
    }

    private void setReplaceModeVisible(boolean visible) {
        replaceLabel.setVisible(visible);
        replaceLabel.setManaged(visible);
        replaceField.setVisible(visible);
        replaceField.setManaged(visible);
        replaceButton.setVisible(visible);
        replaceButton.setManaged(visible);
        replaceAllButton.setVisible(visible);
        replaceAllButton.setManaged(visible);
    }

    private void updateReplacementControls() {
        boolean readOnlyTarget = activeEditor == null || !activeEditor.isEditable();
        replaceField.setDisable(readOnlyTarget);
        replaceButton.setDisable(readOnlyTarget);
        replaceAllButton.setDisable(readOnlyTarget);
    }

    @FXML
    private void onFindFieldKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            if (event.isShiftDown()) onFindPrevious();
            else onFindNext();
            event.consume();
        } else if (event.getCode() == KeyCode.ESCAPE) {
            closeFindReplace();
            event.consume();
        }
    }

    @FXML
    private void onFindNext() {
        IndexRange selection = activeEditor.getSelection();
        String signature = searchSignature();
        boolean skipZeroLength = activeEditor == lastMatchEditor
                && signature.equals(lastSearchSignature)
                && lastMatchStart == lastMatchEnd
                && selection.getLength() == 0
                && activeEditor.getCaretPosition() == lastMatchEnd;

        FindReplaceHelper.FindResult result = FindReplaceHelper.findNext(
                activeEditor.getText(), findField.getText(), matchCaseCheckBox.isSelected(),
                regexCheckBox.isSelected(), selection.getStart(), selection.getEnd(),
                activeEditor.getCaretPosition(), skipZeroLength);
        displayFindResult(result, false, signature);
    }

    @FXML
    private void onFindPrevious() {
        IndexRange selection = activeEditor.getSelection();
        String signature = searchSignature();
        boolean skipZeroLength = activeEditor == lastMatchEditor
                && signature.equals(lastSearchSignature)
                && lastMatchStart == lastMatchEnd
                && selection.getLength() == 0
                && activeEditor.getCaretPosition() == lastMatchEnd;
        FindReplaceHelper.FindResult result = FindReplaceHelper.findPrevious(
                activeEditor.getText(), findField.getText(), matchCaseCheckBox.isSelected(),
                regexCheckBox.isSelected(), selection.getStart(), selection.getEnd(),
                activeEditor.getCaretPosition(), skipZeroLength);
        displayFindResult(result, true, signature);
    }

    private void displayFindResult(FindReplaceHelper.FindResult result, boolean previous, String signature) {
        clearFindError();
        if (result.found()) {
            activeEditor.selectRange(result.start(), result.end());
            activeEditor.requestFollowCaret();
            lastMatchEditor = activeEditor;
            lastSearchSignature = signature;
            lastMatchStart = result.start();
            lastMatchEnd = result.end();
            if (result.outcome() == FindReplaceHelper.Outcome.WRAPPED) {
                findStatusLabel.setText(previous ? "Wrapped to end" : "Wrapped to beginning");
            } else {
                findStatusLabel.setText("Match found");
            }
        } else {
            clearLastMatch();
            if (result.outcome() == FindReplaceHelper.Outcome.INVALID_PATTERN) {
                showFindError("Invalid regex: " + result.error());
            } else {
                findStatusLabel.setText("No matches");
            }
        }
    }

    @FXML
    private void onReplaceCurrent() {
        if (!activeEditor.isEditable()) return;
        IndexRange selection = activeEditor.getSelection();
        FindReplaceHelper.ReplaceResult result = FindReplaceHelper.replaceCurrent(
                activeEditor.getText(), findField.getText(), replaceField.getText(),
                matchCaseCheckBox.isSelected(), regexCheckBox.isSelected(),
                selection.getStart(), selection.getEnd());
        clearFindError();

        if (result.replaced()) {
            String inserted = result.text().substring(result.selectionStart(), result.selectionEnd());
            activeEditor.replaceText(selection.getStart(), selection.getEnd(), inserted);
            activeEditor.selectRange(result.selectionEnd(), result.selectionEnd());
            refreshSourceAfterReplacement();
            findStatusLabel.setText("1 replacement");
            clearLastMatch();
        } else {
            displayReplaceFailure(result);
        }
    }

    @FXML
    private void onReplaceAll() {
        if (!activeEditor.isEditable()) return;
        FindReplaceHelper.ReplaceResult result = FindReplaceHelper.replaceAll(
                activeEditor.getText(), findField.getText(), replaceField.getText(),
                matchCaseCheckBox.isSelected(), regexCheckBox.isSelected());
        clearFindError();

        if (result.replaced()) {
            activeEditor.replaceText(result.text());
            refreshSourceAfterReplacement();
            findStatusLabel.setText(result.count() + (result.count() == 1 ? " replacement" : " replacements"));
            clearLastMatch();
        } else {
            displayReplaceFailure(result);
        }
    }

    private void displayReplaceFailure(FindReplaceHelper.ReplaceResult result) {
        switch (result.outcome()) {
            case INVALID_PATTERN -> showFindError("Invalid regex: " + result.error());
            case INVALID_REPLACEMENT -> findStatusLabel.setText("Invalid replacement: " + result.error());
            case NOT_COMPLETE_MATCH -> findStatusLabel.setText("Selection is not a complete match");
            default -> findStatusLabel.setText("No matches");
        }
    }

    private void refreshSourceAfterReplacement() {
        if (activeEditor == textAreaSource) {
            updateSourceInfo(OpenCC.zhoCheck(textAreaSource.getText()));
        }
    }

    private String searchSignature() {
        return findField.getText() + "\u0000" + matchCaseCheckBox.isSelected()
                + "\u0000" + regexCheckBox.isSelected();
    }

    private void clearLastMatch() {
        lastMatchEditor = null;
        lastSearchSignature = null;
        lastMatchStart = -1;
        lastMatchEnd = -1;
    }

    private void showFindError(String message) {
        findStatusLabel.setText(message);
        if (!findField.getStyleClass().contains("find-invalid")) {
            findField.getStyleClass().add("find-invalid");
        }
    }

    private void clearFindError() {
        findField.getStyleClass().remove("find-invalid");
        clearLastMatch();
    }

    @FXML
    private void onCloseFindReplace() {
        closeFindReplace();
    }

    private void closeFindReplace() {
        hideFindReplace(true);
    }

    private void hideFindReplace(boolean restoreFocus) {
        findReplacePanel.setVisible(false);
        findReplacePanel.setManaged(false);
        findStatusLabel.setText("");
        clearFindError();
        if (restoreFocus) {
            CodeArea editor = activeEditor;
            Platform.runLater(editor::requestFocus);
        }
    }

    private void openGoToLine() {
        tabMain.getTabPane().getSelectionModel().select(tabMain);
        hideFindReplace(false);
        goToLinePanel.setVisible(true);
        goToLinePanel.setManaged(true);
        clearGoToLineError();
        lineNumberField.setText(Integer.toString(activeEditor.getCurrentParagraph() + 1));
        Platform.runLater(() -> {
            lineNumberField.requestFocus();
            lineNumberField.selectAll();
        });
    }

    @FXML
    private void onGoToLineFieldKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            onGoToLine();
            event.consume();
        } else if (event.getCode() == KeyCode.ESCAPE) {
            closeGoToLine();
            event.consume();
        }
    }

    @FXML
    private void onGoToLine() {
        int paragraphCount = activeEditor.getParagraphs().size();
        GoToLineHelper.Result result = GoToLineHelper.validate(
                lineNumberField.getText(), paragraphCount);
        if (!result.valid()) {
            showGoToLineError(result.message());
            lineNumberField.requestFocus();
            lineNumberField.selectAll();
            return;
        }

        CodeArea editor = activeEditor;
        int paragraphIndex = result.paragraphIndex();
        Platform.runLater(() -> {
            EditorNavigationHelper.goToLine(editor, paragraphIndex + 1, false);
            lineNumberField.getStyleClass().remove("find-invalid");
            goToLineStatusLabel.setText(
                    "Line " + (paragraphIndex + 1) + " of " + paragraphCount);
            lineNumberField.requestFocus();
            lineNumberField.selectAll();
        });
    }

    @FXML
    private void onCloseGoToLine() {
        closeGoToLine();
    }

    private void closeGoToLine() {
        hideGoToLine(true);
    }

    private void hideGoToLine(boolean restoreFocus) {
        goToLinePanel.setVisible(false);
        goToLinePanel.setManaged(false);
        clearGoToLineError();
        if (restoreFocus) {
            CodeArea editor = activeEditor;
            Platform.runLater(editor::requestFocus);
        }
    }

    private void showGoToLineError(String message) {
        goToLineStatusLabel.setText(message);
        if (!lineNumberField.getStyleClass().contains("find-invalid")) {
            lineNumberField.getStyleClass().add("find-invalid");
        }
    }

    private void clearGoToLineError() {
        goToLineStatusLabel.setText("");
        lineNumberField.getStyleClass().remove("find-invalid");
    }
} // class DemoFxController
