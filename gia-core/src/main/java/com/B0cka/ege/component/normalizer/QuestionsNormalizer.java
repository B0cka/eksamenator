package com.B0cka.ege.component.normalizer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
public class QuestionsNormalizer {

    private final Set<String> NORMALIZABLE_TYPES = Set.of(
            "4","7", "8", "9", "10", "11", "12", "13", "14", "16"
    );

    private final Pattern STARTS_WITH_NUMBER = Pattern.compile("^(\\d+)\\)\\s*");
    // Типы, где каждая строка = отдельный вариант. Continuation НЕ применяем.
    private static final Set<String> NO_CONTINUATION_TYPES = Set.of("4", "7");

    public String normalize(String questions, String taskType, String subject) {
        if (questions == null || questions.isBlank()) return questions;
        if (!"rus".equals(subject)) return questions;
        if (!NORMALIZABLE_TYPES.contains(taskType)) return questions;

        boolean allowContinuation = !NO_CONTINUATION_TYPES.contains(taskType);

        String[] lines = questions.split("\n");
        List<String> results = new ArrayList<>();
        int autoNumber = 1;
        String pendingNumber = null;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;

            Matcher numMatcher = STARTS_WITH_NUMBER.matcher(trimmed);

            if (numMatcher.find()) {
                String number = numMatcher.group(1);
                String rest = trimmed.substring(numMatcher.end()).trim();

                if (rest.isEmpty()) {
                    pendingNumber = number;
                } else {
                    results.add(number + ") " + rest);
                    pendingNumber = null;
                }
            } else if (pendingNumber != null) {
                results.add(pendingNumber + ") " + trimmed);
                pendingNumber = null;
            } else if (allowContinuation
                    && isContinuation(trimmed)
                    && !results.isEmpty()
                    && !endsWithPunctuation(results.get(results.size() - 1))) {
                // Перенос внутри предложения (только для типов 13, 14, 16)
                int lastIdx = results.size() - 1;
                results.set(lastIdx, results.get(lastIdx) + " " + trimmed);
            } else {
                results.add(autoNumber++ + ") " + trimmed);
            }
        }

        return String.join("\n", results);
    }
    /**
     * Продолжение предыдущего предложения если:
     * 1. Первый буквенный символ — строчный
     * 2. Строка содержит пробел (фраза, а не одно слово)
     *    → защищает тип 4: отдельные слова НЕ склеиваются
     */
    private boolean isContinuation(String line) {
        if (!line.contains(" ")) return false;

        for (char c : line.toCharArray()) {
            if (Character.isLetter(c)) {
                return Character.isLowerCase(c);
            }
        }
        return false;
    }

    /**
     * Предыдущая строка закончилась (. ! ? …) → новая строка = новый вариант
     */
    private boolean endsWithPunctuation(String s) {
        String t = s.trim();
        if (t.isEmpty()) return false;
        char last = t.charAt(t.length() - 1);
        return last == '.' || last == '!' || last == '?' || last == '…';
    }
}