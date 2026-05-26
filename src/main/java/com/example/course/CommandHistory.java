package com.example.course;
import java.util.ArrayDeque;
import java.util.Deque;
public class CommandHistory {
    private final Deque<Command> undoStack = new ArrayDeque<>();
    private final Deque<Command> redoStack = new ArrayDeque<>();
    public void execute(Command command) { command.execute(); undoStack.push(command); redoStack.clear(); }
    public boolean canUndo() { return !undoStack.isEmpty(); }
    public void undo() { if (canUndo()) { Command c = undoStack.pop(); c.undo(); redoStack.push(c); } }
    public boolean canRedo() { return !redoStack.isEmpty(); }
    public void redo() { if (canRedo()) { Command c = redoStack.pop(); c.execute(); undoStack.push(c); } }
}