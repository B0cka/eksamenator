package com.B0cka.hints.ai;

import lombok.Getter;

/** Вызов модели не удался: сеть, HTTP-ошибка или ответ без content. */
@Getter
public class ModelCallException extends RuntimeException {

    /** -1 — не HTTP-ошибка. */
    private final int statusCode;
    private final boolean retryable;

    public ModelCallException(String message, int statusCode, boolean retryable, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.retryable = retryable;
    }

    public static boolean isRetryableStatus(int code) {
        return code == 408 || code == 425 || code == 429 || code >= 500;
    }
}
