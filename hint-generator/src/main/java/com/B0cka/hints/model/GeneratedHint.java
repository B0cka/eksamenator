package com.B0cka.hints.model;

/**
 * Строка task_hints.
 *
 * @param criticModel null, если критик по этому уровню вердикта не дал
 */
public record GeneratedHint(
        int level,
        String body,
        HintStatus status,
        String criticNote,
        String criticModel
) {
}
