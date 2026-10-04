package com.B0cka.hints.pipeline;

/** Ответ модели не соответствует формату, который требует промпт. */
public class ModelOutputException extends RuntimeException {

    public ModelOutputException(String message) {
        super(message);
    }

    public ModelOutputException(String message, Throwable cause) {
        super(message, cause);
    }
}
