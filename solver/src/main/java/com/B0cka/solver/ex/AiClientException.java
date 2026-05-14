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
        this.retryable = determineRetryable(statusCode);
    }

    private static boolean determineRetryable(int code) {
        return code == 429
                || code >= 500
                || code == 408;
    }
}