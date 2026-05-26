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

    @Override
    public boolean isCorrect(String word) {
        if (word == null || word.isBlank()) {
            return true;
        }
        return dictionary.contains(word.toLowerCase());
    }

    /**
     * Подбирает похожие слова из словаря для исправления опечатки.
     * Слова ранжируются по расстоянию Левенштейна (число правок), затем по алфавиту.
     */
    @Override
    public List<String> suggest(String word) {
        if (word == null || word.isBlank()) {
            return List.of();
        }
        String lower = word.toLowerCase();

        // Если слово уже верное — подсказки не нужны.
        if (dictionary.contains(lower)) {
            return List.of();
        }

        // Допустимое число правок зависит от длины слова.
        int maxDistance = lower.length() <= 4 ? 1 : 2;

        List<String> candidates = new ArrayList<>();
        for (String dictWord : dictionary) {
            // Отсекаем слова с сильно отличающейся длиной (ускорение).
            if (Math.abs(dictWord.length() - lower.length()) > maxDistance) {
                continue;
            }
            int dist = levenshtein(lower, dictWord);
            if (dist <= maxDistance) {
                candidates.add(dictWord);
            }
        }

        // Сортируем: сначала ближе по правкам, при равенстве совпадение первой буквы, затем по алфавиту.
        candidates.sort(Comparator
                .comparingInt((String w) -> levenshtein(lower, w))
                .thenComparing(w -> sameFirstLetter(lower, w) ? 0 : 1)
                .thenComparing(Comparator.naturalOrder()));

        // Берём не более 7 вариантов и восстанавливаем регистр исходного слова.
        List<String> result = new ArrayList<>();
        for (String w : candidates) {
            result.add(matchCase(word, w));
            if (result.size() >= 7) {
                break;
            }
        }
        return result;
    }

    private static boolean sameFirstLetter(String a, String b) {
        return !a.isEmpty() && !b.isEmpty() && a.charAt(0) == b.charAt(0);
    }

    /** Приводит регистр подсказки к регистру исходного слова (с заглавной — если исходное с заглавной). */
    private static String matchCase(String original, String suggestion) {
        if (!original.isEmpty() && Character.isUpperCase(original.charAt(0)) && !suggestion.isEmpty()) {
            return Character.toUpperCase(suggestion.charAt(0)) + suggestion.substring(1);
        }
        return suggestion;
    }

    /** Классическое расстояние Левенштейна (количество вставок/удалений/замен). */
    private static int levenshtein(String a, String b) {
        int n = a.length();
        int m = b.length();
        if (n == 0) return m;
        if (m == 0) return n;

        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];

        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }

        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = (ca == b.charAt(j - 1)) ? 0 : 1;
                curr[j] = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }
}
