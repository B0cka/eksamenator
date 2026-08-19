package com.B0cka.ege.dto.error;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record PaymentError(
        String error,
        @JsonProperty("payment_id") UUID paymentId
) {}
