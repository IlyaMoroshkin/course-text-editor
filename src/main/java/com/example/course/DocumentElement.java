package com.example.course;

import javafx.scene.canvas.GraphicsContext;

public interface DocumentElement {
    void render(GraphicsContext gc, double x, double y);
    double getHeight();
    String getId();
}