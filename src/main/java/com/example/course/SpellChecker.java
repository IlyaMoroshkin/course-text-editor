package com.example.course;
import java.util.List;
public interface SpellChecker {
    List<SpellError> check(String text);
    default List<String> suggest(String word) { return List.of(); }
    default boolean isCorrect(String word) { return true; }
}