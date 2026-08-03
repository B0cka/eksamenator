package com.B0cka.common.dto;
public enum FipiAnswerType {

    /** Краткий ответ — видимый input[name=answer] (большинство заданий части 1) */
    SHORT_ANSWER,

    /** Множественный выбор — варианты с onclick*=selectVariant */
    MULTI_CHOICE,

    /** Соответствие — select[name^=ans] */
    MATCHING,

    /** Развёрнутый ответ — формы проверки нет вообще (часть 2, проверяется экспертом) */
    OPEN_ANSWER,

    /** Форма есть, но её структура не распознана */
    UNKNOWN
}