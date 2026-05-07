package com.example.course;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

public class TextElement implements DocumentElement {
    private String text;
    private final Font font;

    public TextElement(String text) {
        this.text = text;
        this.font = Font.font("Segoe UI", 16);
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    @Override
    public void render(GraphicsContext gc, double x, double y) {
        gc.setFont(font);
        gc.setFill(Color.BLACK);
        gc.fillText(text, x, y + font.getSize());
    }

    @Override
    public double getHeight() {
        return font.getSize() + 6;
    }

    @Override
    public String getId() {
        return "txt_" + text.hashCode();
    }
}