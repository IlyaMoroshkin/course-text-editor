package com.example.course;

public class InsertElementCommand implements Command {
    private final Document document;
    private final DocumentElement element;

    public InsertElementCommand(Document document, DocumentElement element) {
        this.document = document;
        this.element = element;
    }

    @Override
    public void execute() {
        document.addElement(element);
    }

    @Override
    public void undo() {
        document.removeLast();
    }
}