package com.example.course;

import java.util.List;

public interface SpellChecker {
    List<SpellError> check(String text);
}