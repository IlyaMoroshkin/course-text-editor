package com.example.course;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.web.HTMLEditor;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class MainApp extends Application {
    private Document document;
    private CommandHistory history;
    private SpellChecker spellChecker;
    private HTMLEditor htmlEditor;
    private Label statusBar;
    private boolean spellCheckerEnabled = false;

    @Override
    public void start(Stage primaryStage) {
        document = new Document();
        history = new CommandHistory();
        spellChecker = createSpellChecker();

        statusBar = new Label("Статус: Готов к работе");
        statusBar.setStyle("-fx-background-color: #f8f9fa; -fx-padding: 8px; -fx-border-color: #dee2e6; -fx-border-width: 1px 0 0 0; -fx-text-fill: #6c757d;");

        htmlEditor = new HTMLEditor();
        htmlEditor.setMinHeight(300);
        htmlEditor.setHtmlText("<p>Введите текст здесь...</p>");
        VBox.setVgrow(htmlEditor, Priority.ALWAYS);

        // Живая проверка с подчёркиванием
        Timeline liveCheckTimer = new Timeline();
        liveCheckTimer.setCycleCount(Timeline.INDEFINITE);
        liveCheckTimer.getKeyFrames().add(
                new KeyFrame(Duration.millis(600), e -> {
                    String plainText = htmlToPlainText(htmlEditor.getHtmlText());
                    checkSpellingAndShowStatus(plainText);
                    highlightErrorsInEditor(plainText);
                })
        );
        liveCheckTimer.play();

        VBox root = createInterface();
        root.getChildren().add(statusBar);

        Scene scene = new Scene(root, 900, 650);
        primaryStage.setTitle("Текстовый редактор (Курсовая ООП)");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(600);
        primaryStage.setMinHeight(450);
        primaryStage.setMaximized(true);
        primaryStage.show();
    }

    private void highlightErrorsInEditor(String text) {
        if (!spellCheckerEnabled || text.trim().isEmpty()) {
            return;
        }

        List<SpellError> errors = spellChecker.check(text);
        if (errors.isEmpty()) {
            return;
        }

        String currentHtml = htmlEditor.getHtmlText();
        String highlightedHtml = currentHtml;

        // Просто заменяем каждое ошибочное слово
        for (SpellError error : errors) {
            String errorWord = error.word();
            String highlightedWord = "<span style='text-decoration: underline; color: red;'>"
                    + errorWord + "</span>";

            // Экранируем спецсимволы для replaceFirst
            highlightedHtml = highlightedHtml.replaceFirst(
                    "\\b" + java.util.regex.Pattern.quote(errorWord) + "\\b",
                    highlightedWord
            );
        }

        if (!highlightedHtml.equals(currentHtml)) {
            htmlEditor.setHtmlText(highlightedHtml);
        }
    }

    private VBox createInterface() {
        Button btnAdd = new Button(" Добавить в документ");
        Button btnClear = new Button(" Очистить поле");
        Button btnImage = new Button("🖼 Вставить изображение");
        Button btnUndo = new Button("↩ Отменить");
        Button btnRedo = new Button(" Повторить");

        btnAdd.setStyle("-fx-base: #28a745; -fx-text-fill: white; -fx-font-weight: bold;");
        btnUndo.setDisable(true);
        btnRedo.setDisable(true);

        btnAdd.setOnAction(e -> {
            String plainText = htmlToPlainText(htmlEditor.getHtmlText());
            if (!plainText.isEmpty()) {
                history.execute(new InsertElementCommand(document, new TextElement(plainText)));
                htmlEditor.setHtmlText("<p></p>");
                htmlEditor.requestFocus();
                showInfo("Успешно", "Текст сохранен в документ.");
                checkSpellingAndShowStatus("");
            }
        });

        btnClear.setOnAction(e -> {
            htmlEditor.setHtmlText("<p></p>");
            htmlEditor.requestFocus();
            checkSpellingAndShowStatus("");
        });

        btnImage.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Выберите изображение");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Картинки", "*.png", "*.jpg", "*.jpeg"));
            var file = fc.showOpenDialog(btnImage.getScene().getWindow());
            if (file != null) {
                try {
                    history.execute(new InsertElementCommand(document, new ImageElement(file.toURI().toString())));
                    showInfo("Успешно", "Изображение добавлено.");
                } catch (Exception ex) {
                    showError("Ошибка", "Не удалось загрузить картинку.");
                }
            }
        });

        btnUndo.setOnAction(e -> { history.undo(); updateButtons(btnUndo, btnRedo); });
        btnRedo.setOnAction(e -> { history.redo(); updateButtons(btnUndo, btnRedo); });

        document.getElements().addListener((javafx.collections.ListChangeListener<DocumentElement>) c ->
                updateButtons(btnUndo, btnRedo)
        );

        HBox row1 = new HBox(10, btnAdd, btnClear, btnImage);
        HBox row2 = new HBox(10, btnUndo, btnRedo);

        VBox layout = new VBox(10,
                new Label("📝 Ввод текста (ошибки подчёркиваются красным):"),
                htmlEditor,
                row1, row2
        );
        layout.setPadding(new Insets(10));
        return layout;
    }

    private String htmlToPlainText(String html) {
        if (html == null || html.isEmpty()) return "";
        return html.replaceAll("<br\\s*/?>", "\n")
                .replaceAll("</p>", "\n")
                .replaceAll("<[^>]*>", " ")
                .replaceAll("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private void updateButtons(Button btnUndo, Button btnRedo) {
        btnUndo.setDisable(!history.canUndo());
        btnRedo.setDisable(!history.canRedo());
    }

    private void checkSpellingAndShowStatus(String text) {
        if (!spellCheckerEnabled) {
            statusBar.setText("⚠ Проверка орфографии ОТКЛЮЧЕНА (нет словаря)");
            statusBar.setStyle("-fx-text-fill: #dc3545; -fx-background-color: #fff3cd; -fx-padding: 8px; -fx-font-weight: bold;");
            return;
        }

        if (text == null || text.trim().isEmpty()) {
            statusBar.setText("Статус: Введите текст");
            statusBar.setStyle("-fx-text-fill: #6c757d; -fx-background-color: #f8f9fa; -fx-padding: 8px;");
            return;
        }

        List<SpellError> errors = spellChecker.check(text);
        int count = document.getElements().size();

        if (errors.isEmpty()) {
            statusBar.setText("✅ Ошибок не найдено. В документе элементов: " + count);
            statusBar.setStyle("-fx-text-fill: #28a745; -fx-background-color: #f8f9fa; -fx-padding: 8px;");
        } else {
            StringBuilder errorList = new StringBuilder();
            for (int i = 0; i < Math.min(3, errors.size()); i++) {
                errorList.append("\"").append(errors.get(i).word()).append("\" ");
            }
            if (errors.size() > 3) {
                errorList.append("и ещё ").append(errors.size() - 3).append(" ");
            }

            statusBar.setText("⚠ Ошибки: " + errorList.toString().trim() + " | Элементов: " + count);
            statusBar.setStyle("-fx-text-fill: #dc3545; -fx-font-weight: bold; -fx-background-color: #f8d7da; -fx-padding: 8px;");
        }
    }

    private void showError(String title, String msg) {
        new Alert(Alert.AlertType.ERROR, msg) {{ setTitle(title); setHeaderText(null); }}.showAndWait();
    }
    private void showInfo(String title, String msg) {
        new Alert(Alert.AlertType.INFORMATION, msg) {{ setTitle(title); setHeaderText(null); }}.showAndWait();
    }

    private SpellChecker createSpellChecker() {
        Path dictPath = Path.of("dict.txt");
        if (!dictPath.toFile().exists()) {
            System.err.println("❌ ОШИБКА: Файл dict.txt НЕ НАЙДЕН!");
            System.err.println("Создайте файл dict.txt в корне проекта (рядом с pom.xml)");
            spellCheckerEnabled = false;
            return text -> List.of();
        }

        try {
            DictionarySpellChecker checker = new DictionarySpellChecker(dictPath);
            int size = checker.getDictionarySize();
            System.out.println("✅ Словарь успешно загружен! Слов в базе: " + size);

            if (size == 0) {
                System.err.println("⚠ ВНИМАНИЕ: Словарь пустой! Добавьте слова в dict.txt");
                spellCheckerEnabled = false;
            } else {
                spellCheckerEnabled = true;
            }

            return checker;
        } catch (IOException e) {
            System.err.println("❌ Ошибка чтения словаря: " + e.getMessage());
            spellCheckerEnabled = false;
            return text -> List.of();
        }
    }

    public static void main(String[] args) { launch(args); }
}