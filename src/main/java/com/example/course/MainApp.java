package com.example.course;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.web.HTMLEditor;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainApp extends Application {
    private Document document;
    private CommandHistory history;
    private SpellChecker spellChecker;
    private HTMLEditor htmlEditor;
    private Label statusBar;
    private boolean spellCheckerEnabled = false;

    private ContextMenu suggestionMenu;
    private WebView editorWebView;

    // Поля для умной проверки орфографии (Polling)
    private String lastCheckedHtml = "";
    private int idleTicks = 0;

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

        suggestionMenu = new ContextMenu();

        // --- УМНЫЙ ОПРОС (POLLING) С ЗАДЕРЖКОЙ 1 СЕКУНДА ---
        // Проверяем каждые 500мс, но запускаем проверку ТОЛЬКО если текст не менялся 1 сек (2 тика)
        lastCheckedHtml = htmlEditor.getHtmlText();

        Timeline pollTimer = new Timeline();
        pollTimer.setCycleCount(Timeline.INDEFINITE);
        pollTimer.getKeyFrames().add(new KeyFrame(Duration.millis(500), e -> {
            String currentHtml = htmlEditor.getHtmlText();

            // Если текст совпадает с тем, что был полсекунды назад
            if (currentHtml.equals(lastCheckedHtml)) {
                idleTicks++;
                // Если текст не менялся 2 тика (1 сек) -> запускаем проверку
                if (idleTicks >= 2) {
                    String plainText = htmlToPlainText(currentHtml);
                    checkSpellingAndShowStatus(plainText);
                    highlightErrorsInEditor(plainText);
                    // Обновляем эталон после внесения span-тегов, чтобы не зациклиться
                    lastCheckedHtml = htmlEditor.getHtmlText();
                    idleTicks = 0;
                }
            } else {
                // Если текст изменился, запоминаем его и сбрасываем таймер
                lastCheckedHtml = currentHtml;
                idleTicks = 0;
            }
        }));
        pollTimer.play();

        VBox root = createInterface();
        root.getChildren().add(statusBar);

        Scene scene = new Scene(root, 900, 650);
        primaryStage.setTitle("Текстовый редактор (Курсовая ООП)");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(600);
        primaryStage.setMinHeight(450);
        primaryStage.setMaximized(true);
        primaryStage.show();

        Platform.runLater(this::setupSuggestionContextMenu);
    }

    /**
     * Настраивает контекстное меню «как в Word»: правый клик по слову показывает
     * список похожих правильных слов, выбор заменяет ошибочное слово в тексте.
     */
    private void setupSuggestionContextMenu() {
        editorWebView = (WebView) htmlEditor.lookup(".web-view");
        if (editorWebView == null) {
            // Скин ещё не готов — пробуем ещё раз чуть позже.
            Platform.runLater(this::setupSuggestionContextMenu);
            return;
        }
        editorWebView.setContextMenuEnabled(false);
        editorWebView.setOnContextMenuRequested(ev -> {
            suggestionMenu.hide();
            suggestionMenu.getItems().clear();
            final double x = ev.getX();
            final double y = ev.getY();
            String word = jsWordAt(x, y);
            if (word != null) {
                word = word.trim();
            }
            if (!spellCheckerEnabled || word == null || word.isEmpty()) {
                ev.consume();
                return;
            }
            if (spellChecker.isCorrect(word)) {
                ev.consume();
                return;
            }

            MenuItem header = new MenuItem("Заменить «" + word + "» на:");
            header.setDisable(true);
            suggestionMenu.getItems().add(header);
            suggestionMenu.getItems().add(new SeparatorMenuItem());

            List<String> suggestions = spellChecker.suggest(word);
            if (suggestions.isEmpty()) {
                MenuItem none = new MenuItem("(нет подходящих вариантов)");
                none.setDisable(true);
                suggestionMenu.getItems().add(none);
            } else {
                for (String s : suggestions) {
                    MenuItem item = new MenuItem(s);
                    item.setStyle("-fx-font-weight: bold;");
                    final String replacement = s;
                    item.setOnAction(a -> applySuggestion(x, y, replacement));
                    suggestionMenu.getItems().add(item);
                }
            }
            suggestionMenu.show(editorWebView, ev.getScreenX(), ev.getScreenY());
            ev.consume();
        });
    }

    private void applySuggestion(double x, double y, String replacement) {
        replaceWordViaJs(x, y, replacement);
        String plainText = htmlToPlainText(htmlEditor.getHtmlText());
        highlightErrorsInEditor(plainText);
        checkSpellingAndShowStatus(plainText);
        // Обновляем эталонный текст, чтобы таймер не триггерил перерисовку сразу же
        lastCheckedHtml = htmlEditor.getHtmlText();
    }

    private String jsWordAt(double x, double y) {
        String script =
                "(function(){try{" +
                        "var r=document.caretRangeFromPoint(" + (int) x + "," + (int) y + ");" +
                        "if(!r)return '';var n=r.startContainer;if(n.nodeType!==3)return '';" +
                        "var t=n.textContent,o=r.startOffset;var w=/[A-Za-z\\u0400-\\u04FF']/;" +
                        "var s=o,e=o;while(s>0&&w.test(t.charAt(s-1)))s--;" +
                        "while(e<t.length&&w.test(t.charAt(e)))e++;" +
                        "return t.substring(s,e);}catch(err){return '';}})()";
        try {
            Object result = editorWebView.getEngine().executeScript(script);
            return result == null ? "" : result.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    private void replaceWordViaJs(double x, double y, String replacement) {
        String rep = "\"" + replacement.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        String script =
                "(function(){try{" +
                        "var r=document.caretRangeFromPoint(" + (int) x + "," + (int) y + ");" +
                        "if(!r)return false;var n=r.startContainer;if(n.nodeType!==3)return false;" +
                        "var t=n.textContent,o=r.startOffset;var w=/[A-Za-z\\u0400-\\u04FF']/;" +
                        "var s=o,e=o;while(s>0&&w.test(t.charAt(s-1)))s--;" +
                        "while(e<t.length&&w.test(t.charAt(e)))e++;" +
                        "n.textContent=t.substring(0,s)+" + rep + "+t.substring(e);" +
                        "return true;}catch(err){return false;}})()";
        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ex) {
            showError("Ошибка", "Не удалось заменить слово.");
        }
    }

    /**
     * Подсвечивает ошибки красным. Если исправлено вручную — убирает подсветку.
     */
    private void highlightErrorsInEditor(String plainText) {
        if (!spellCheckerEnabled) {
            return;
        }

        String currentHtml = htmlEditor.getHtmlText();

        // 1️⃣ Жёстко убираем ВСЕ старые подчёркивания (span class="spell-err")
        String cleanedHtml = currentHtml.replaceAll("(?is)<span[^>]*class=['\"]spell-err['\"][^>]*>(.*?)</span>", "$1");
        // На случай если HTMLEditor поменял порядок атрибутов
        cleanedHtml = cleanedHtml.replaceAll("(?is)<span[^>]*class=['\"][^'\"]*spell-err[^'\"]*['\"][^>]*>(.*?)</span>", "$1");

        // 2️ Если текста нет или ошибок нет -> применяем очищенный HTML
        if (plainText.trim().isEmpty()) {
            if (!cleanedHtml.equals(currentHtml)) htmlEditor.setHtmlText(cleanedHtml);
            return;
        }

        List<SpellError> errors = spellChecker.check(plainText);

        if (errors.isEmpty()) {
            // Если ошибок нет, убедимся, что в редакторе чистый текст
            if (!cleanedHtml.equals(currentHtml)) {
                htmlEditor.setHtmlText(cleanedHtml);
            }
            return;
        }

        // 3️ Если есть ошибки -> добавляем подчёркивания только к ним на базе очищенного текста
        String resultHtml = cleanedHtml;
        LinkedHashSet<String> errorWords = new LinkedHashSet<>();
        for (SpellError err : errors) errorWords.add(err.word());

        List<String> sortedWords = new ArrayList<>(errorWords);
        sortedWords.sort((a, b) -> Integer.compare(b.length(), a.length())); // Сначала длинные слова

        for (String w : sortedWords) {
            String span = "<span class=\"spell-err\" style=\"text-decoration: underline; "
                    + "text-decoration-color: red; text-decoration-style: wavy; color: red;\">" + w + "</span>";
            String pattern = "(?<![\\p{L}])" + Pattern.quote(w) + "(?![\\p{L}])";
            resultHtml = resultHtml.replaceAll(pattern, Matcher.quoteReplacement(span));
        }

        // 4️⃣ Обновляем редактор только если HTML реально изменился
        if (!resultHtml.equals(currentHtml)) {
            htmlEditor.setHtmlText(resultHtml);
            htmlEditor.requestFocus(); // Возвращаем фокус
        }
    }

    private VBox createInterface() {
        Button btnAdd = new Button("➕ Добавить в документ");
        Button btnClear = new Button("🧹 Очистить поле");
        Button btnImage = new Button(" Вставить изображение");
        Button btnUndo = new Button("↩ Отменить");
        Button btnRedo = new Button("↪ Повторить");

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
                lastCheckedHtml = htmlEditor.getHtmlText(); // Reset polling
            }
        });

        btnClear.setOnAction(e -> {
            htmlEditor.setHtmlText("<p></p>");
            htmlEditor.requestFocus();
            checkSpellingAndShowStatus("");
            lastCheckedHtml = htmlEditor.getHtmlText(); // Reset polling
        });

        btnImage.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Выберите изображение");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Картинки", "*.png", "*.jpg", "*.jpeg"));
            File file = fc.showOpenDialog(btnImage.getScene().getWindow());
            if (file != null) {
                openInPaintAndInsert(file);
            }
        });

        btnUndo.setOnAction(e -> {
            history.undo();
            updateButtons(btnUndo, btnRedo);
            lastCheckedHtml = htmlEditor.getHtmlText();
        });

        btnRedo.setOnAction(e -> {
            history.redo();
            updateButtons(btnUndo, btnRedo);
            lastCheckedHtml = htmlEditor.getHtmlText();
        });

        document.getElements().addListener((javafx.collections.ListChangeListener<DocumentElement>) c -> {
            updateButtons(btnUndo, btnRedo);
            // При изменении модели (Undo/Redo) обновляем эталон, чтобы таймер знал
            lastCheckedHtml = htmlEditor.getHtmlText();
        });

        HBox row1 = new HBox(10, btnAdd, btnClear, btnImage);
        HBox row2 = new HBox(10, btnUndo, btnRedo);

        VBox layout = new VBox(10,
                new Label("📝 Ввод текста (ошибки подчёркиваются красным; правый клик по слову — варианты замены):"),
                htmlEditor,
                row1, row2
        );
        layout.setPadding(new Insets(10));
        return layout;
    }

    /**
     * Открывает изображение в Paint для изменения размера.
     */
    private void openInPaintAndInsert(File source) {
        try {
            String name = source.getName();
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : ".png";
            Path tempCopy = Files.createTempFile("doc_img_", ext);
            Files.copy(source.toPath(), tempCopy, StandardCopyOption.REPLACE_EXISTING);

            showInfo("Откроется Paint",
                    "Сейчас откроется программа Paint для изменения размера рисунка.\n"
                            + "1. Нажмите «Изменить размер» и задайте нужный размер.\n"
                            + "2. Сохраните файл сочетанием клавиш Ctrl+S.\n"
                            + "3. Закройте окно Paint.\n"
                            + "После закрытия Paint изображение будет добавлено в документ.");

            Thread worker = new Thread(() -> {
                try {
                    // Используем полный путь к Paint (версия из Microsoft Store)
                    String paintPath = "C:\\Users\\Илюша\\AppData\\Local\\Microsoft\\WindowsApps\\Microsoft.Paint_8wekyb3d8bbwe\\mspaint.exe";

                    ProcessBuilder pb = new ProcessBuilder(paintPath, tempCopy.toAbsolutePath().toString());
                    Process process = pb.start();
                    process.waitFor();

                    Platform.runLater(() -> {
                        try {
                            String imagePath = tempCopy.toAbsolutePath().toString();
                            // Преобразуем путь в URL формат для HTML (file:///C:/...)
                            String htmlImagePath = imagePath.replace("\\", "/");
                            String imgTag = "<img src=\"file:///" + htmlImagePath + "\" style=\"max-width: 100%; height: auto; margin: 10px 0;\" />";

                            String currentHtml = htmlEditor.getHtmlText();
                            if (currentHtml.contains("Введите текст здесь")) {
                                htmlEditor.setHtmlText(imgTag);
                            } else {
                                htmlEditor.setHtmlText(currentHtml + "<p>" + imgTag + "</p>");
                            }

                            // Также сохраняем в модель данных
                            ImageElement element = new ImageElement(imagePath);
                            history.execute(new InsertElementCommand(document, element));

                            showInfo("Успешно", String.format(
                                    "Изображение вставлено в документ.%nРазмер: %.0f × %.0f px.",
                                    element.getWidth(), element.getHeight()));

                            lastCheckedHtml = htmlEditor.getHtmlText(); // Update polling baseline

                        } catch (Exception ex) {
                            showError("Ошибка", "Не удалось вставить изображение:\n" + ex.getMessage());
                            ex.printStackTrace();
                        }
                    });
                } catch (IOException ioe) {
                    Platform.runLater(() -> showError("Ошибка Paint",
                            "Не удалось запустить Paint.\nПроверьте путь к mspaint.exe.\n" + ioe.getMessage()));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
            });
            worker.setDaemon(true);
            worker.start();

        } catch (IOException e) {
            showError("Ошибка", "Не удалось подготовить файл изображения для Paint.");
        }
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

            statusBar.setText("⚠ Ошибки (правый клик для замены): " + errorList.toString().trim() + " | Элементов: " + count);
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
            spellCheckerEnabled = false;
            return new SpellChecker() {
                @Override public List<SpellError> check(String text) { return List.of(); }
            };
        }

        try {
            DictionarySpellChecker checker = new DictionarySpellChecker(dictPath);
            int size = checker.getDictionarySize();
            System.out.println("✅ Словарь успешно загружен! Слов в базе: " + size);
            spellCheckerEnabled = size > 0;
            return checker;
        } catch (IOException e) {
            spellCheckerEnabled = false;
            return new SpellChecker() {
                @Override public List<SpellError> check(String text) { return List.of(); }
            };
        }
    }

    public static void main(String[] args) { launch(args); }
}