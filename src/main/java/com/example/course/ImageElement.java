package com.example.course;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;

public class ImageElement implements DocumentElement {
    private final Image image;
    private final double width;
    private final double height;

    public ImageElement(String path) {
        this.image = new Image(path);
        this.width = image.getWidth();
        this.height = image.getHeight();
    }

    @Override
    public void render(GraphicsContext gc, double x, double y) {
        gc.drawImage(image, x, y, width, height);
    }

    @Override
    public double getHeight() {
        return height;
    }

    @Override
    public String getId() {
        return "img_" + image.hashCode();
    }
}