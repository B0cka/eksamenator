package com.B0cka.hints.model;

/**
 * Задание-кандидат из ege_tasks. taskHash считает SQL (см. HintRepository) — единственное место,
 * где определён отпечаток версии задания.
 */
public record TaskForHints(
        long id,
        String externalId,
        String subject,
        String taskType,
        String formulation,
        String questionHtml,
        String answer,
        String taskHash
) {

    /** formulation — плоский текст с маркерами [РИС N]; если его нет, берём questionHtml. */
    public String condition() {
        return formulation != null && !formulation.isBlank() ? formulation : questionHtml;
    }
}
