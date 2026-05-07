package com.example.course;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

public class Document {
    private final ObservableList<DocumentElement> elements;

    public Document() {
        this.elements = FXCollections.observableArrayList();
    }

    public ObservableList<DocumentElement> getElements() {
        return elements;
    }

    public void addElement(DocumentElement element) {
        elements.add(element);
    }

    public void removeLast() {
        if (!elements.isEmpty()) {
            elements.remove(elements.size() - 1);
        }
    }

    public String getAllText() {
        StringBuilder sb = new StringBuilder();
        for (DocumentElement el : elements) {
            if (el instanceof TextElement) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(((TextElement) el).getText());
            }
        }
        return sb.toString();
    }
}