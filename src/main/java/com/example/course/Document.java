package com.example.course;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import java.util.Collections;
import java.util.List;

public class Document {
    private final ObservableList<DocumentElement> elements = FXCollections.observableArrayList();
    public ObservableList<DocumentElement> getElements() { return elements; }
    public void addElement(DocumentElement el) { elements.add(el); }
    public void removeLast() { if (!elements.isEmpty()) elements.remove(elements.size() - 1); }
}