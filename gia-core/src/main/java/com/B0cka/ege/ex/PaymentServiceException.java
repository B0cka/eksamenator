package com.B0cka.ege.ex;

import com.B0cka.ege.dto.error.PaymentError;

import java.util.UUID;

public final class PaymentServiceException extends RuntimeException {
    private final int status;
    private final PaymentError error;

    public PaymentServiceException(int status, PaymentError error) {
        super("payment-service returned HTTP " + status + ": " + error.error());
        this.status = status;
        this.error = error;
    }

    public int status() { return status; }
    public UUID paymentId() { return error.paymentId(); }
}