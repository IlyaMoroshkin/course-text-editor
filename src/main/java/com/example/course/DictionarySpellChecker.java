package com.example.course;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class DictionarySpellChecker implements SpellChecker {
    private final Set<String> dictionary;
    private final Pattern wordPattern;

    public DictionarySpellChecker(Path dictFile) throws IOException {
        // Читаем файл строго в UTF-8
        dictionary = Files.readAllLines(dictFile, StandardCharsets.UTF_8).stream()
                .map(String::toLowerCase)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());

        // Паттерн для поиска слов (буквы и апострофы)
        wordPattern = Pattern.compile("[\\p{L}']+");
    }

    // Метод для отладки (чтобы видеть в консоли, сколько слов загрузилось)
    public int getDictionarySize() {
        return dictionary.size();
    }

    @Override
    public List<SpellError> check(String text) {
        List<SpellError> errors = new ArrayList<>();
        Matcher m = wordPattern.matcher(text);

        while (m.find()) {
            String word = m.group().toLowerCase();
            // Если слова нет в словаре — добавляем ошибку
            if (!dictionary.contains(word)) {
                errors.add(new SpellError(m.start(), m.end(), m.group()));
            }
        }
        return errors;
    }
}