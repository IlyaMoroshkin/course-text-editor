package com.example.course;

public interface Command {
    void execute();
    void undo();
}