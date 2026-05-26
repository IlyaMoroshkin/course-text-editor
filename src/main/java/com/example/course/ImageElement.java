package com.example.course;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;

import java.io.File;

public class ImageElement implements DocumentElement {
    private final Image image;
    private final double width;
    private final double height;

    public ImageElement(String path) {
        // ✅ Правильно создаем URI из пути к файлу
        String uri;
        if (path.startsWith("file:") || path.startsWith("http")) {
            uri = path;
        } else {
            // Для локальных файлов создаем правильный file:// URI
            uri = new File(path).toURI().toString();
        }

        this.image = new Image(uri);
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

    public double getWidth() {
        return width;
    }

    @Override
    public String getId() {
        return "img_" + image.hashCode();
    }
}