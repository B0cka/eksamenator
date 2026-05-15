package com.B0cka.solver.ex;

import lombok.Getter;

@Getter
public class AiClientException extends RuntimeException {

    private final int statusCode;
    private final boolean retryable;

    public AiClientException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = -1;
        this.retryable = true;
    }

    public AiClientException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
        this.retryable = isRetryable(statusCode);
    }

    public AiClientException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.retryable = isRetryable(statusCode);
    }

    private static boolean isRetryable(int code) {
        return code == 408 || code == 425 || code == 429 || code >= 500;
    }
}