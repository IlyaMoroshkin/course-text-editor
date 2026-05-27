package com.example.course;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;

import java.io.FileOutputStream;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.web.HTMLEditor;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class MainApp extends Application {

    private SpellChecker spellChecker;

    private HTMLEditor htmlEditor;

    private boolean spellCheckerEnabled = false;

    private ContextMenu suggestionMenu;
    private WebView editorWebView;

    private String lastCheckedText = "";

    @Override
    public void start(Stage primaryStage) {

        spellChecker = createSpellChecker();

        htmlEditor = new HTMLEditor();

        htmlEditor.setMinHeight(300);
        htmlEditor.setPrefHeight(900);
        htmlEditor.setMaxHeight(Double.MAX_VALUE);
        htmlEditor.setMaxWidth(Double.MAX_VALUE);

        htmlEditor.setStyle("""
                -fx-background-color: #d9d9d9;
                -fx-control-inner-background: #d9d9d9;
                -fx-padding: 0;
                """);

        setEditorHtml("<p>Введите текст здесь...</p>");

        suggestionMenu = new ContextMenu();

        Timeline spellCheckTimer = new Timeline();
        spellCheckTimer.setCycleCount(Timeline.INDEFINITE);
        spellCheckTimer.getKeyFrames().add(
                new KeyFrame(Duration.millis(800), e -> {
                    String currentText = getPlainTextFromEditor();

                    if (!currentText.equals(lastCheckedText) && !currentText.trim().isEmpty()) {
                        checkSpellingAndShowStatus(currentText);
                        highlightErrorsInEditor(currentText);
                        lastCheckedText = currentText;

                    } else if (currentText.trim().isEmpty()) {
                        clearHighlights();
                        lastCheckedText = "";
                        checkSpellingAndShowStatus("");
                    }
                })
        );
        spellCheckTimer.play();

        BorderPane root = createInterface();

        Scene scene = new Scene(root, 1000, 750, Color.rgb(217, 217, 217));

        primaryStage.setTitle("Текстовый редактор (Курсовая ООП)");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(800);
        primaryStage.setMinHeight(600);
        primaryStage.setMaximized(true);
        primaryStage.show();

        primaryStage.heightProperty().addListener((obs, oldValue, newValue) ->
                Platform.runLater(this::stretchEditorToBottom)
        );

        primaryStage.widthProperty().addListener((obs, oldValue, newValue) ->
                Platform.runLater(this::stretchEditorToBottom)
        );

        Platform.runLater(() -> {
            initEditorWebView();
            setupSuggestionContextMenu();
            stretchEditorToBottom();
        });
    }

    private BorderPane createInterface() {

        Button btnImage = new Button("🖼 Вставить изображение");

        Button btnSaveDocx = new Button("💾 Сохранить .docx");

        btnSaveDocx.setOnAction(e -> saveTextToDocx());

        btnImage.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Выберите изображение");
            fc.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Картинки", "*.png", "*.jpg", "*.jpeg")
            );

            File file = fc.showOpenDialog(btnImage.getScene().getWindow());

            if (file != null) {
                openInPaintAndInsert(file);
            }
        });

        HBox topPanel = new HBox(8, btnImage, btnSaveDocx);

        topPanel.setAlignment(Pos.CENTER_LEFT);
        topPanel.setPadding(new Insets(3, 6, 3, 6));
        topPanel.setMinHeight(34);
        topPanel.setMaxHeight(34);
        topPanel.setStyle("""
                -fx-background-color: #d9d9d9;
                -fx-border-color: #cfcfcf;
                -fx-border-width: 0 0 1px 0;
                """);

        BorderPane root = new BorderPane();

        root.setTop(topPanel);
        root.setCenter(htmlEditor);

        root.setPadding(Insets.EMPTY);
        root.setStyle("-fx-background-color: #d9d9d9;");

        BorderPane.setMargin(htmlEditor, Insets.EMPTY);
        BorderPane.setAlignment(htmlEditor, Pos.CENTER);

        return root;
    }

    private void initEditorWebView() {

        removeHtmlEditorGrayStrip();
        hideUnwantedHtmlEditorToolbarControls();
        hideHorizontalRuleButton();

        WebView foundWebView = (WebView) htmlEditor.lookup(".web-view");

        if (foundWebView == null) {
            Platform.runLater(this::initEditorWebView);
            return;
        }

        if (editorWebView != foundWebView) {
            editorWebView = foundWebView;

            editorWebView.setStyle("-fx-background-color: #d9d9d9;");
            editorWebView.setContextMenuEnabled(false);

            editorWebView.getEngine()
                    .getLoadWorker()
                    .stateProperty()
                    .addListener((obs, oldState, newState) -> {
                        if (newState == Worker.State.SUCCEEDED) {
                            Platform.runLater(this::applyEditorStyles);
                        }
                    });
        }

        applyEditorStyles();

        Timeline delayedFix = new Timeline(
                new KeyFrame(Duration.millis(100), e -> applyEditorStyles()),
                new KeyFrame(Duration.millis(300), e -> applyEditorStyles()),
                new KeyFrame(Duration.millis(600), e -> applyEditorStyles())
        );
        delayedFix.play();
    }

    private void applyEditorStyles() {
        removeHtmlEditorGrayStrip();
        hideUnwantedHtmlEditorToolbarControls();
        hideHorizontalRuleButton();
        injectWordLikeStyles();
        ensureA4PageWrapper();
        stretchEditorToBottom();
    }

    private void stretchEditorToBottom() {

        if (htmlEditor == null || htmlEditor.getScene() == null) return;

        double sceneHeight = htmlEditor.getScene().getHeight();
        double editorTopY = htmlEditor.localToScene(0, 0).getY();

        double editorHeight = Math.max(300, sceneHeight - editorTopY);

        htmlEditor.setPrefHeight(editorHeight);
        htmlEditor.setMaxHeight(Double.MAX_VALUE);
        htmlEditor.setMaxWidth(Double.MAX_VALUE);

        if (editorWebView == null) return;

        double toolbarHeight = 0;

        for (Node toolbar : htmlEditor.lookupAll(".tool-bar")) {
            double h = toolbar.getBoundsInParent().getHeight();

            if (h <= 0 && toolbar instanceof Region) {
                h = ((Region) toolbar).prefHeight(-1);
            }

            if (h > 0) {
                toolbarHeight += h;
            }
        }

        double webViewHeight = Math.max(250, editorHeight - toolbarHeight - 4);

        editorWebView.setMinHeight(0);
        editorWebView.setPrefHeight(webViewHeight);
        editorWebView.setMaxHeight(Double.MAX_VALUE);
        editorWebView.setMaxWidth(Double.MAX_VALUE);

        Node node = editorWebView;

        while (node != null && node != htmlEditor) {

            VBox.setVgrow(node, Priority.ALWAYS);
            HBox.setHgrow(node, Priority.ALWAYS);
            GridPane.setVgrow(node, Priority.ALWAYS);
            GridPane.setHgrow(node, Priority.ALWAYS);

            if (node instanceof Region) {
                Region region = (Region) node;

                region.setMinHeight(0);
                region.setPrefHeight(webViewHeight);
                region.setMaxHeight(Double.MAX_VALUE);

                region.setMaxWidth(Double.MAX_VALUE);
            }

            Parent parent = node.getParent();

            if (parent == null) {
                break;
            }

            node = parent;
        }
    }

    private void removeHtmlEditorGrayStrip() {
        if (htmlEditor == null) return;

        htmlEditor.lookupAll(".tool-bar").forEach(node ->
                node.setStyle("-fx-background-color: #eeeeee;")
        );

        htmlEditor.lookupAll(".scroll-pane").forEach(node ->
                node.setStyle("-fx-background-color: #d9d9d9; -fx-padding: 0;")
        );

        htmlEditor.lookupAll(".viewport").forEach(node ->
                node.setStyle("-fx-background-color: #d9d9d9;")
        );

        htmlEditor.lookupAll(".web-view").forEach(node ->
                node.setStyle("-fx-background-color: #d9d9d9;")
        );
    }

    /**
     * Убирает элементы стандартной панели HTMLEditor:
     * отступы, списки, цвет текста, цвет фона.
     */
    private void hideUnwantedHtmlEditorToolbarControls() {
        if (htmlEditor == null) return;

        String[] selectors = {
                "#outdentButton",
                "#indentButton",
                "#bulletsButton",
                "#numbersButton",
                "#foregroundColorButton",
                "#backgroundColorButton",

                ".outdent",
                ".indent",
                ".bullets",
                ".numbers",
                ".foreground",
                ".background",

                ".html-editor-outdent",
                ".html-editor-indent",
                ".html-editor-bullets",
                ".html-editor-numbers",
                ".html-editor-foreground",
                ".html-editor-background",
                ".html-editor-foreground-color",
                ".html-editor-background-color"
        };

        for (String selector : selectors) {
            try {
                htmlEditor.lookupAll(selector).forEach(this::hideNode);
            } catch (Exception ignored) {}
        }

        for (Node node : getAllNodes(htmlEditor)) {
            if (isUnwantedToolbarControl(node)) {
                hideNode(node);
            }
        }

        hideTailOfFirstToolbar();
    }

    /**
     * Убирает кнопку с горизонтальной линией.
     * Это последняя кнопка во второй панели после B / I / U / зачёркивания.
     */
    private void hideHorizontalRuleButton() {
        if (htmlEditor == null) return;

        String[] selectors = {
                "#insertHorizontalRuleButton",
                ".insert-horizontal-rule",
                ".html-editor-hr",
                ".horizontal-rule"
        };

        for (String selector : selectors) {
            try {
                htmlEditor.lookupAll(selector).forEach(this::hideNode);
            } catch (Exception ignored) {}
        }

        List<ToolBar> toolBars = new ArrayList<>();

        for (Node node : htmlEditor.lookupAll(".tool-bar")) {
            if (node instanceof ToolBar) {
                toolBars.add((ToolBar) node);
            }
        }

        if (toolBars.size() < 2) return;

        toolBars.sort(Comparator.comparingDouble(tb -> {
            try {
                return tb.localToScene(0, 0).getY();
            } catch (Exception e) {
                return 0;
            }
        }));

        ToolBar secondToolBar = toolBars.get(1);

        int buttonCount = 0;

        for (Node item : secondToolBar.getItems()) {
            if (item instanceof ButtonBase) {
                buttonCount++;

                /*
                 * 1 — Bold
                 * 2 — Italic
                 * 3 — Underline
                 * 4 — Strikethrough
                 * 5 — кнопка с горизонтальной линией
                 */
                if (buttonCount > 4) {
                    hideNode(item);
                }

            } else if (item instanceof Separator) {
                if (buttonCount >= 4) {
                    hideNode(item);
                }
            }
        }
    }

    /**
     * Запасной способ:
     * в первой стандартной панели HTMLEditor оставляем первые 7 кнопок:
     * вырезать, копировать, вставить, выравнивание.
     * Всё после них убираем: отступы, списки, цвета.
     */
    private void hideTailOfFirstToolbar() {
        if (htmlEditor == null) return;

        List<ToolBar> toolBars = new ArrayList<>();

        for (Node node : htmlEditor.lookupAll(".tool-bar")) {
            if (node instanceof ToolBar) {
                toolBars.add((ToolBar) node);
            }
        }

        if (toolBars.isEmpty()) return;

        toolBars.sort(Comparator.comparingDouble(tb -> {
            try {
                return tb.localToScene(0, 0).getY();
            } catch (Exception e) {
                return 0;
            }
        }));

        ToolBar firstToolBar = toolBars.get(0);

        int controlsCount = 0;

        for (Node item : firstToolBar.getItems()) {

            if (item instanceof ButtonBase || item instanceof ComboBoxBase) {
                controlsCount++;

                if (controlsCount > 7) {
                    hideNode(item);
                }

            } else if (item instanceof Separator) {
                if (controlsCount >= 7) {
                    hideNode(item);
                }
            }
        }
    }

    private boolean isUnwantedToolbarControl(Node node) {

        if (!(node instanceof ButtonBase) && !(node instanceof ComboBoxBase)) {
            return false;
        }

        String signature = getNodeSignature(node);

        return signature.contains("outdent")
                || signature.contains("indent")
                || signature.contains("bullet")
                || signature.contains("bullets")
                || signature.contains("number")
                || signature.contains("numbered")
                || signature.contains("foreground")
                || signature.contains("background")
                || signature.contains("text color")
                || signature.contains("font color")
                || signature.contains("fill")
                || signature.contains("colorpicker")
                || signature.contains("color-picker");
    }

    private String getNodeSignature(Node node) {
        StringBuilder sb = new StringBuilder();

        if (node.getId() != null) {
            sb.append(node.getId()).append(" ");
        }

        for (String styleClass : node.getStyleClass()) {
            sb.append(styleClass).append(" ");
        }

        if (node instanceof Control) {
            Tooltip tooltip = ((Control) node).getTooltip();

            if (tooltip != null && tooltip.getText() != null) {
                sb.append(tooltip.getText()).append(" ");
            }
        }

        if (node instanceof Labeled) {
            String text = ((Labeled) node).getText();

            if (text != null) {
                sb.append(text).append(" ");
            }
        }

        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private List<Node> getAllNodes(Parent root) {
        List<Node> nodes = new ArrayList<>();
        Deque<Node> stack = new ArrayDeque<>();

        stack.add(root);

        while (!stack.isEmpty()) {
            Node node = stack.removeFirst();
            nodes.add(node);

            if (node instanceof Parent) {
                Parent parent = (Parent) node;
                stack.addAll(parent.getChildrenUnmodifiable());
            }
        }

        return nodes;
    }

    private void hideNode(Node node) {
        if (node == null) return;

        node.setVisible(false);
        node.setManaged(false);
        node.setDisable(true);
    }

    private void setEditorHtml(String html) {
        if (htmlEditor == null) return;

        htmlEditor.setHtmlText(html);

        Platform.runLater(this::applyEditorStyles);
    }

    private void injectWordLikeStyles() {
        if (editorWebView == null) return;

        String css = """
                html {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    min-height: 100vh;
                    background: #d9d9d9 !important;
                }

                body {
                    margin: 0;
                    padding: 8px 0 25px 0;
                    width: 100%;
                    min-height: 100vh;
                    box-sizing: border-box;
                    background: #d9d9d9 !important;
                    overflow-x: hidden;
                }

                #a4-page {
                    display: block !important;
                    width: 210mm;

                    min-height: 1000mm !important;

                    margin: 0 auto;
                    background: #ffffff !important;
                    box-shadow: 0 2px 18px rgba(0,0,0,0.25);
                    box-sizing: border-box;
                    padding: 15mm 20mm 20mm 20mm;
                    font-family: "Times New Roman", Times, serif;
                    font-size: 12pt;
                    line-height: 1.6;
                    outline: none;
                }

                #a4-page p {
                    margin: 0 0 12pt 0;
                }

                #a4-page img {
                    max-width: 100% !important;
                    height: auto !important;
                    display: block;
                    margin: 8px auto;
                }

                #a4-page .spell-err {
                    border-bottom: 2px solid #e53935;
                    padding-bottom: 1px;
                    cursor: context-menu;
                }

                #a4-page:empty::before {
                    content: " ";
                    display: block;
                    height: 1em;
                }

                div:not(#a4-page),
                p,
                span,
                td,
                li {
                    background: transparent !important;
                }
                """;

        String script =
                "(function(){"
                        + "var old=document.getElementById('word-like-style');"
                        + "if(old) old.remove();"
                        + "var s=document.createElement('style');"
                        + "s.id='word-like-style';"
                        + "s.textContent=" + jsQuote(css) + ";"
                        + "document.head.appendChild(s);"
                        + "})();";

        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ignored) {}
    }

    private void ensureA4PageWrapper() {
        if (editorWebView == null) return;

        String script = """
                (function(){
                  try{
                    var b = document.body;
                    if(!b) return;

                    var page = document.getElementById('a4-page');

                    if(!page){
                      page = document.createElement('div');
                      page.id = 'a4-page';
                      page.setAttribute('contenteditable', 'true');

                      var nodesToMove = [];

                      for(var i = 0; i < b.childNodes.length; i++){
                        var n = b.childNodes[i];

                        if(n.nodeName !== 'SCRIPT' && n.nodeName !== 'STYLE'){
                          nodesToMove.push(n);
                        }
                      }

                      nodesToMove.forEach(function(n){
                        page.appendChild(n);
                      });

                      b.appendChild(page);
                    }

                    if(!page.innerHTML || !page.innerHTML.trim()){
                      page.innerHTML = '<p><br></p>';
                    }

                    b.setAttribute('contenteditable', 'false');
                    page.setAttribute('contenteditable', 'true');

                  }catch(e){
                    console.error('ensureA4PageWrapper:', e);
                  }
                })();
                """;

        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ignored) {}
    }

    private void setupSuggestionContextMenu() {

        if (editorWebView == null) {
            Platform.runLater(this::setupSuggestionContextMenu);
            return;
        }

        editorWebView.setContextMenuEnabled(false);

        editorWebView.setOnContextMenuRequested(ev -> {

            suggestionMenu.hide();
            suggestionMenu.getItems().clear();

            double x = ev.getX();
            double y = ev.getY();

            String word = jsWordAt(x, y);
            if (word != null) word = word.trim();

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
                MenuItem none = new MenuItem("(нет вариантов)");
                none.setDisable(true);
                suggestionMenu.getItems().add(none);
            } else {
                for (String s : suggestions) {
                    MenuItem item = new MenuItem(s);
                    final String replacement = s;

                    item.setOnAction(a -> {
                        replaceWordViaJs(x, y, replacement);

                        String newText = getPlainTextFromEditor();
                        highlightErrorsInEditor(newText);
                        checkSpellingAndShowStatus(newText);
                        lastCheckedText = newText;
                    });

                    suggestionMenu.getItems().add(item);
                }
            }

            suggestionMenu.show(editorWebView, ev.getScreenX(), ev.getScreenY());
            ev.consume();
        });
    }

    private String jsWordAt(double x, double y) {

        String script =
                "(function(){try{"
                        + "var r=document.caretRangeFromPoint(" + (int) x + "," + (int) y + ");"
                        + "if(!r) return '';"
                        + "var n=r.startContainer;"
                        + "if(!n || n.nodeType!==3) return '';"
                        + "var t=n.textContent, o=r.startOffset;"
                        + "var w=/[A-Za-z\\u0400-\\u04FF']/;"
                        + "var s=o,e=o;"
                        + "while(s>0 && w.test(t.charAt(s-1))) s--;"
                        + "while(e<t.length && w.test(t.charAt(e))) e++;"
                        + "return t.substring(s,e);"
                        + "}catch(err){return '';}})()";

        try {
            Object result = editorWebView.getEngine().executeScript(script);
            return result == null ? "" : result.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    private void replaceWordViaJs(double x, double y, String replacement) {

        if (editorWebView == null) return;

        String rep = jsQuote(replacement);
        int repLen = replacement.length();

        String script =
                "(function(){try{"
                        + "var sx=window.scrollX, sy=window.scrollY;"
                        + "var r=document.caretRangeFromPoint(" + (int) x + "," + (int) y + ");"
                        + "if(!r) return false;"
                        + "var n=r.startContainer;"
                        + "if(!n || n.nodeType!==3) return false;"
                        + "var t=n.textContent, o=r.startOffset;"
                        + "var w=/[A-Za-z\\u0400-\\u04FF']/;"
                        + "var s=o,e=o;"
                        + "while(s>0 && w.test(t.charAt(s-1))) s--;"
                        + "while(e<t.length && w.test(t.charAt(e))) e++;"
                        + "n.textContent = t.substring(0,s) + " + rep + " + t.substring(e);"
                        + "var sel=window.getSelection();"
                        + "if(sel){"
                        + "  sel.removeAllRanges();"
                        + "  var nr=document.createRange();"
                        + "  var pos=Math.min(s + " + repLen + ", n.textContent.length);"
                        + "  nr.setStart(n, pos);"
                        + "  nr.collapse(true);"
                        + "  sel.addRange(nr);"
                        + "}"
                        + "window.scrollTo(sx, sy);"
                        + "return true;"
                        + "}catch(err){return false;}})()";

        try {
            editorWebView.requestFocus();
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ex) {
            showError("Ошибка", "Не удалось заменить слово.");
        }
    }

    private String getPlainTextFromEditor() {
        if (editorWebView == null) {
            return htmlToPlainText(htmlEditor.getHtmlText());
        }

        try {
            Object result = editorWebView.getEngine().executeScript("""
                    (function(){
                      var root = document.getElementById('a4-page') || document.body;
                      return root.innerText || '';
                    })();
                    """);

            return result == null ? "" : result.toString().trim();

        } catch (Exception ex) {
            return htmlToPlainText(htmlEditor.getHtmlText());
        }
    }

    private void clearHighlights() {
        if (editorWebView == null) return;

        String script = """
                (function(){
                  try{
                    var root = document.getElementById('a4-page') || document.body;
                    var spans = Array.from(root.querySelectorAll('span.spell-err'));

                    spans.forEach(function(sp){
                      var p = sp.parentNode;
                      while(sp.firstChild) p.insertBefore(sp.firstChild, sp);
                      p.removeChild(sp);
                    });

                    root.normalize();

                  }catch(e){}
                })();
                """;

        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ignored) {}
    }

    private void highlightErrorsInEditor(String plainText) {

        if (!spellCheckerEnabled) return;
        if (editorWebView == null) return;

        LinkedHashSet<String> unique = new LinkedHashSet<>();

        if (plainText != null && !plainText.trim().isEmpty()) {
            for (SpellError e : spellChecker.check(plainText)) {
                if (e != null && e.word() != null && !e.word().isBlank()) {
                    unique.add(e.word());
                }
            }
        }

        List<String> words = new ArrayList<>(unique);
        words.sort((a, b) -> Integer.compare(b.length(), a.length()));

        String jsArray = toJsArray(words);

        String script = """
                (function(){
                  try{
                    var root = document.getElementById('a4-page') || document.body;

                    function getCaretOffset(){
                      var sel = window.getSelection();
                      if(!sel || sel.rangeCount===0) return -1;

                      var r0 = sel.getRangeAt(0);
                      var r = r0.cloneRange();

                      r.selectNodeContents(root);
                      r.setEnd(r0.startContainer, r0.startOffset);

                      return r.toString().length;
                    }

                    function setCaretOffset(offset){
                      if(offset < 0) return;

                      var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
                      var node;
                      var count = 0;

                      while((node = walker.nextNode())){
                        var len = node.nodeValue ? node.nodeValue.length : 0;

                        if(offset <= count + len){
                          var range = document.createRange();
                          range.setStart(node, Math.max(0, offset - count));
                          range.collapse(true);

                          var sel = window.getSelection();
                          sel.removeAllRanges();
                          sel.addRange(range);
                          return;
                        }

                        count += len;
                      }
                    }

                    var caret = getCaretOffset();
                    var sx = window.scrollX;
                    var sy = window.scrollY;

                    var spans = Array.from(root.querySelectorAll('span.spell-err'));

                    spans.forEach(function(sp){
                      var p = sp.parentNode;

                      while(sp.firstChild) {
                        p.insertBefore(sp.firstChild, sp);
                      }

                      p.removeChild(sp);
                    });

                    root.normalize();

                    var words = %s;

                    if(!words || !words.length){
                      window.scrollTo(sx, sy);
                      setCaretOffset(caret);
                      return;
                    }

                    var isLetter = function(ch){
                      return /[A-Za-z\\u0400-\\u04FF']/.test(ch);
                    };

                    function wrapInTextNode(node, word){
                      var t = node.nodeValue;

                      if(!t || t.indexOf(word) === -1) return;

                      var i = 0;
                      var frag = document.createDocumentFragment();
                      var changed = false;

                      while(true){
                        var pos = t.indexOf(word, i);

                        if(pos === -1) break;

                        var before = (pos > 0) ? t.charAt(pos - 1) : '';
                        var afterPos = pos + word.length;
                        var after = (afterPos < t.length) ? t.charAt(afterPos) : '';

                        var leftOk  = (pos === 0) || !isLetter(before);
                        var rightOk = (afterPos === t.length) || !isLetter(after);

                        if(leftOk && rightOk){
                          if(pos > i) {
                            frag.appendChild(document.createTextNode(t.substring(i, pos)));
                          }

                          var s = document.createElement('span');
                          s.className = 'spell-err';
                          s.textContent = word;
                          frag.appendChild(s);

                          i = afterPos;
                          changed = true;

                        } else {
                          frag.appendChild(document.createTextNode(t.substring(i, pos + 1)));
                          i = pos + 1;
                        }
                      }

                      if(!changed) return;

                      if(i < t.length) {
                        frag.appendChild(document.createTextNode(t.substring(i)));
                      }

                      node.parentNode.replaceChild(frag, node);
                    }

                    function wrapWord(word){
                      var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
                      var nodes = [];

                      while(walker.nextNode()) {
                        nodes.push(walker.currentNode);
                      }

                      nodes.forEach(function(n){
                        wrapInTextNode(n, word);
                      });
                    }

                    words.forEach(wrapWord);

                    window.scrollTo(sx, sy);
                    setCaretOffset(caret);

                  }catch(e){}
                })();
                """.formatted(jsArray);

        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ignored) {}
    }

    private void saveTextToDocx() {

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Сохранить документ");
        fileChooser.setInitialFileName("document.docx");

        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Документ Word (*.docx)", "*.docx")
        );

        File file = fileChooser.showSaveDialog(htmlEditor.getScene().getWindow());

        if (file == null) {
            return;
        }

        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".docx")) {
            file = new File(file.getParentFile(), file.getName() + ".docx");
        }

        String text = getTextForDocx();

        if (text == null || text.trim().isEmpty()) {
            showError("Сохранение", "Нет текста для сохранения.");
            return;
        }

        try (
                XWPFDocument docx = new XWPFDocument();
                FileOutputStream out = new FileOutputStream(file)
        ) {

            String normalizedText = text
                    .replace("\r\n", "\n")
                    .replace("\r", "\n");

            String[] lines = normalizedText.split("\n", -1);

            for (String line : lines) {
                XWPFParagraph paragraph = docx.createParagraph();
                XWPFRun run = paragraph.createRun();

                run.setFontFamily("Times New Roman");
                run.setFontSize(12);
                run.setText(line);
            }

            docx.write(out);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Сохранение");
            alert.setHeaderText(null);
            alert.setContentText("Документ успешно сохранён:\n" + file.getAbsolutePath());
            alert.showAndWait();

        } catch (Exception ex) {
            showError("Ошибка сохранения", "Не удалось сохранить .docx файл:\n" + ex.getMessage());
        }
    }

    private String getTextForDocx() {

        if (editorWebView == null) {
            return htmlToPlainText(htmlEditor.getHtmlText());
        }

        try {
            Object result = editorWebView.getEngine().executeScript("""
                (function(){
                    var root = document.getElementById('a4-page') || document.body;

                    if(!root) return '';

                    var clone = root.cloneNode(true);

                    var errorSpans = Array.from(clone.querySelectorAll('span.spell-err'));

                    errorSpans.forEach(function(sp){
                        var parent = sp.parentNode;

                        while(sp.firstChild) {
                            parent.insertBefore(sp.firstChild, sp);
                        }

                        parent.removeChild(sp);
                    });

                    var text = clone.innerText || '';

                    if(text.trim() === 'Введите текст здесь...') {
                        return '';
                    }

                    return text;
                })();
                """);

            return result == null ? "" : result.toString();

        } catch (Exception ex) {
            return htmlToPlainText(htmlEditor.getHtmlText());
        }
    }

    private void openInPaintAndInsert(File source) {
        try {
            String name = source.getName();
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : ".png";

            Path tempCopy = Files.createTempFile("doc_img_", ext);
            Files.copy(source.toPath(), tempCopy, StandardCopyOption.REPLACE_EXISTING);

            Thread worker = new Thread(() -> {
                try {
                    Process process = new ProcessBuilder(
                            "mspaint",
                            tempCopy.toAbsolutePath().toString()
                    ).start();

                    process.waitFor();

                    Platform.runLater(() -> {
                        try {
                            String imgTag = "<img src=\"file:///"
                                    + tempCopy.toAbsolutePath().toString().replace("\\", "/")
                                    + "\" style=\"max-width:100%;height:auto;\" />";

                            appendHtmlViaJs(imgTag);

                        } catch (Exception ex) {
                            showError("Ошибка", "Не удалось вставить изображение.");
                        }
                    });

                } catch (Exception ex) {
                    Platform.runLater(() -> showError("Ошибка", "Не удалось открыть Paint."));
                }
            });

            worker.setDaemon(true);
            worker.start();

        } catch (IOException e) {
            showError("Ошибка", "Не удалось подготовить файл.");
        }
    }

    private void appendHtmlViaJs(String htmlFragment) {
        if (editorWebView == null) {
            Platform.runLater(() -> appendHtmlViaJs(htmlFragment));
            return;
        }

        String script = """
                (function(){
                  var root = document.getElementById('a4-page') || document.body;
                  root.insertAdjacentHTML('beforeend', %s);
                })();
                """.formatted(jsQuote(htmlFragment));

        try {
            editorWebView.getEngine().executeScript(script);
        } catch (Exception ex) {
            setEditorHtml(htmlEditor.getHtmlText() + htmlFragment);
        }
    }

    private String htmlToPlainText(String html) {
        if (html == null || html.isEmpty()) return "";

        return html
                .replaceAll("<br\\s*/?>", "\n")
                .replaceAll("(?i)</p>", "\n")
                .replaceAll("<[^>]*>", " ")
                .replaceAll("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private void checkSpellingAndShowStatus(String text) {
        // Панель статуса убрана.
        // Метод оставлен, чтобы не ломать таймер проверки орфографии.
    }

    private void showError(String title, String msg) {
        new Alert(Alert.AlertType.ERROR, msg) {{
            setTitle(title);
            setHeaderText(null);
        }}.showAndWait();
    }

    private SpellChecker createSpellChecker() {
        Path dictPath = Path.of("dict.txt");

        if (!dictPath.toFile().exists()) {
            spellCheckerEnabled = false;
            return text -> List.of();
        }

        try {
            DictionarySpellChecker checker = new DictionarySpellChecker(dictPath);
            spellCheckerEnabled = checker.getDictionarySize() > 0;
            return checker;

        } catch (IOException e) {
            spellCheckerEnabled = false;
            return text -> List.of();
        }
    }

    private String toJsArray(List<String> words) {
        StringBuilder sb = new StringBuilder("[");

        for (int i = 0; i < words.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(jsQuote(words.get(i)));
        }

        sb.append("]");
        return sb.toString();
    }

    private String jsQuote(String s) {
        if (s == null) return "''";

        return "'" + s
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\r", "\\r")
                .replace("\n", "\\n") + "'";
    }

    public static void main(String[] args) {
        launch(args);
    }
}